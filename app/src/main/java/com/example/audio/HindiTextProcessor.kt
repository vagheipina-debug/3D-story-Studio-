package com.example.audio

import com.example.model.CharacterPresetType
import com.example.model.VoiceGender
import java.text.Normalizer

data class ProcessedDialogueText(
    val originalCleanText: String,
    val spokenText: String,
    val displaySubtitleText: String,
    val isHindi: Boolean,
    val wasTransliterated: Boolean,
    val resolvedLanguageTag: String
)

/**
 * Offline Hindi / Hinglish text normalizer, stage-tag stripper, Devanagari transliterator,
 * and safe prosody guard for crisp native hi-IN TTS synthesis and clean Devanagari subtitles.
 */
object HindiTextProcessor {

    const val HINDI_LOCALE_TAG = "hi-IN"
    const val HINDI_MALE_NEURAL_ID = "hi-IN-MadhurNeural"
    const val HINDI_FEMALE_NEURAL_ID = "hi-IN-SwaraNeural"

    // Safe prosody limits for Hindi voices: extreme pitch/rate shifts degrade hi-IN clarity
    const val HINDI_DEFAULT_PITCH = 1.0f
    const val HINDI_MIN_PITCH = 0.88f // ~ -15Hz safe window
    const val HINDI_MAX_PITCH = 1.12f // ~ +15Hz safe window
    const val HINDI_DEFAULT_RATE = 1.0f
    const val HINDI_MIN_RATE = 0.90f  // -10%
    const val HINDI_MAX_RATE = 1.10f  // +10%

    private val STAGE_TAG_REGEX = Regex("\\[[^\\]]*\\]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val TOKEN_REGEX = Regex("([A-Za-z']+)|([^A-Za-z']+)")

    fun stripStageDirections(rawText: String): String {
        return rawText
            .replace(STAGE_TAG_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Applies Unicode NFC normalization (equivalent to Python unicodedata.normalize("NFC", text))
     * so Devanagari matras and nuqta characters compose cleanly.
     */
    fun normalizeUnicodeNfc(text: String): String {
        return Normalizer.normalize(text, Normalizer.Form.NFC)
    }

    fun containsDevanagari(text: String): Boolean {
        return text.any { it in '\u0900'..'\u097F' }
    }

    fun containsGujarati(text: String): Boolean {
        return text.any { it in '\u0A80'..'\u0AFF' }
    }

    fun containsLatinLetters(text: String): Boolean {
        return text.any { it in 'a'..'z' || it in 'A'..'Z' }
    }

    fun isHindiLocale(tag: String?): Boolean {
        if (tag.isNullOrBlank()) return false
        val lower = tag.trim().lowercase()
        return lower == "hi" || lower.startsWith("hi-") || lower.startsWith("hi_")
    }

    fun isGujaratiLocale(tag: String?): Boolean {
        if (tag.isNullOrBlank()) return false
        val lower = tag.trim().lowercase()
        return lower == "gu" || lower.startsWith("gu-") || lower.startsWith("gu_")
    }

    /**
     * Automatically detects Devanagari (hi-IN) or Gujarati (gu-IN) per line so Indian-language
     * dialogue never gets routed to an English voice.
     */
    fun resolveScriptLanguage(text: String, globalLanguageTag: String?): String {
        return when {
            containsDevanagari(text) -> "hi-IN"
            containsGujarati(text) -> "gu-IN"
            !globalLanguageTag.isNullOrBlank() && globalLanguageTag != "auto" -> globalLanguageTag
            else -> "en-IN"
        }
    }

    /**
     * Strips stage directions ([SCENE:], [CAM:], [SFX:], [EMOTE:], [EMOTION:]),
     * parenthetical emotion notes, inline audio tags, and vocal markers while preserving
     * natural punctuation (including Hindi danda '।').
     */
    fun cleanTextForTts(rawText: String, preserveVocalTags: Boolean = false): String {
        var cleaned = rawText
            .replace(Regex("""\|\s*audio\s*:[^|\]]*""", RegexOption.IGNORE_CASE), " ")
            .replace(STAGE_TAG_REGEX, " ")
            .replace(Regex("""\([^)]{1,28}\)"""), " ")
        if (!preserveVocalTags) {
            cleaned = cleaned.replace(Regex("""<[^>]{1,24}>"""), " ")
        }
        return normalizeUnicodeNfc(cleaned.replace(MULTI_SPACE_REGEX, " ").trim())
    }

    fun clampPitchHzOffset(pitchHz: Float): Float {
        if (!pitchHz.isFinite()) return 0f
        return pitchHz.coerceIn(-4f, 4f)
    }

    fun clampRatePercent(ratePercent: Float): Float {
        if (!ratePercent.isFinite()) return 0f
        return ratePercent.coerceIn(-10f, 12f)
    }

    fun shouldTreatAsHindi(
        cleanedText: String,
        voiceLanguageTag: String?,
        activeProjectLangCode: String?
    ): Boolean {
        return containsDevanagari(cleanedText) ||
            isHindiLocale(voiceLanguageTag) ||
            isHindiLocale(activeProjectLangCode)
    }

    fun safeHindiPitch(requestedPitch: Float): Float {
        if (!requestedPitch.isFinite()) return HINDI_DEFAULT_PITCH
        return requestedPitch.coerceIn(HINDI_MIN_PITCH, HINDI_MAX_PITCH)
    }

    fun safeHindiSpeechRate(requestedRate: Float): Float {
        if (!requestedRate.isFinite()) return HINDI_DEFAULT_RATE
        return requestedRate.coerceIn(HINDI_MIN_RATE, HINDI_MAX_RATE)
    }

    fun resolveEffectiveGender(
        explicitGender: VoiceGender,
        presetType: CharacterPresetType?
    ): VoiceGender {
        return when {
            explicitGender != VoiceGender.AUTO -> explicitGender
            presetType == CharacterPresetType.FEMALE -> VoiceGender.FEMALE
            else -> VoiceGender.MALE
        }
    }

    fun neuralHindiVoiceLabel(gender: VoiceGender): String {
        return if (gender == VoiceGender.FEMALE) HINDI_FEMALE_NEURAL_ID else HINDI_MALE_NEURAL_ID
    }

    /**
     * Full TTS preprocessing pipeline:
     * 1) Strips bracketed stage/camera directions ([...]) so they are never spoken aloud.
     * 2) Applies Unicode NFC normalization for Devanagari matras & nuqtas.
     * 3) Forces native hi-IN locale whenever Hindi mode is active or Devanagari is present
     *    (never routes Hindi text to en-US or en-IN).
     * 4) Automatically transliterates Romanized Hindi / Hinglish (Latin text) to clean Devanagari
     *    when Hindi language mode is active.
     */
    fun preprocessForTts(
        rawText: String,
        voiceLanguageTag: String?,
        activeProjectLangCode: String?
    ): ProcessedDialogueText {
        val stripped = stripStageDirections(rawText)
        val nfcOriginal = normalizeUnicodeNfc(stripped)
        val isHindi = shouldTreatAsHindi(nfcOriginal, voiceLanguageTag, activeProjectLangCode)

        val shouldTransliterate = isHindi && containsLatinLetters(nfcOriginal)
        val spoken = if (shouldTransliterate) {
            normalizeUnicodeNfc(transliterateHinglishToDevanagari(nfcOriginal))
        } else {
            nfcOriginal
        }

        val resolvedLocale = when {
            isHindi -> HINDI_LOCALE_TAG
            !voiceLanguageTag.isNullOrBlank() -> voiceLanguageTag
            else -> "en-US"
        }

        return ProcessedDialogueText(
            originalCleanText = nfcOriginal,
            spokenText = spoken,
            displaySubtitleText = spoken,
            isHindi = isHindi,
            wasTransliterated = shouldTransliterate,
            resolvedLanguageTag = resolvedLocale
        )
    }

    /**
     * Deterministic offline Romanized Hindi / Hinglish to Devanagari transliterator.
     * Uses a curated dictionary for high-frequency conversational Hindi words & story names,
     * falling back to a phonetic consonant-matra Devanagari rules engine for arbitrary words.
     */
    fun transliterateHinglishToDevanagari(input: String): String {
        if (input.isBlank()) return ""
        val out = StringBuilder(input.length * 2)
        for (match in TOKEN_REGEX.findAll(input)) {
            val word = match.groups[1]?.value
            if (word != null) {
                val lower = word.lowercase()
                val mapped = HINGLISH_LEXICON[lower] ?: transliterateWordPhonetically(lower)
                out.append(mapped)
            } else {
                val nonWord = match.value
                out.append(nonWord)
            }
        }
        return normalizeUnicodeNfc(out.toString())
    }

    private fun transliterateWordPhonetically(word: String): String {
        val clean = word.replace("'", "")
        if (clean.isEmpty()) return ""
        val sb = StringBuilder()
        var i = 0
        val n = clean.length

        while (i < n) {
            // Check independent vowel at start of word or right after another vowel
            val isStart = i == 0
            val vowelMatch = matchVowel(clean, i)
            if (vowelMatch != null) {
                val (indep, _, len) = vowelMatch
                sb.append(indep)
                i += len
                continue
            }

            // Match consonant cluster
            val consMatch = matchConsonant(clean, i)
            if (consMatch != null) {
                val (consDeva, cLen) = consMatch
                i += cLen

                // Check for following vowel matra
                val nextVowel = matchVowel(clean, i)
                if (nextVowel != null) {
                    val (_, matra, vLen) = nextVowel
                    sb.append(consDeva)
                    sb.append(matra)
                    i += vLen
                } else {
                    // Check for nasal 'n' or 'm' before another consonant -> Anusvara
                    sb.append(consDeva)
                    if (i < n) {
                        val nextCons = matchConsonant(clean, i)
                        if (nextCons != null) {
                            // Insert virama (halant) only for clear medial conjuncts where first consonant isn't 'r'/'n' at simple boundary
                            if ((clean[i - cLen] == 'n' || clean[i - cLen] == 'm') && sb.isNotEmpty() && !isStart) {
                                // Convert trailing न/म to anusvara before consonant
                                sb.setLength(sb.length - consDeva.length)
                                sb.append('\u0902')
                            }
                        }
                    }
                }
            } else {
                sb.append(clean[i])
                i++
            }
        }
        return sb.toString()
    }

    // Triple(independentVowel, dependentMatra, consumedChars)
    private fun matchVowel(s: String, i: Int): Triple<String, String, Int>? {
        if (i >= s.length) return null
        val rem = s.length - i
        if (rem >= 2) {
            when (s.substring(i, i + 2)) {
                "aa" -> return Triple("आ", "ा", 2)
                "ee", "ii" -> return Triple("ई", "ी", 2)
                "oo", "uu" -> return Triple("ऊ", "ू", 2)
                "ai", "ae" -> return Triple("ऐ", "ै", 2)
                "au", "ao" -> return Triple("औ", "ौ", 2)
            }
        }
        return when (s[i]) {
            'a' -> Triple("अ", "", 1)
            'i' -> Triple("इ", "ि", 1)
            'u' -> Triple("उ", "ु", 1)
            'e' -> Triple("ए", "े", 1)
            'o' -> Triple("ओ", "ो", 1)
            else -> null
        }
    }

    private fun matchConsonant(s: String, i: Int): Pair<String, Int>? {
        if (i >= s.length) return null
        val rem = s.length - i
        if (rem >= 3) {
            when (s.substring(i, i + 3)) {
                "chh" -> return "छ" to 3
                "ksh" -> return "क्ष" to 3
                "shr" -> return "श्र" to 3
            }
        }
        if (rem >= 2) {
            when (s.substring(i, i + 2)) {
                "kh" -> return "ख" to 2
                "gh" -> return "घ" to 2
                "ch" -> return "च" to 2
                "jh" -> return "झ" to 2
                "th" -> return "थ" to 2
                "dh" -> return "ध" to 2
                "ph" -> return "फ" to 2
                "bh" -> return "भ" to 2
                "sh" -> return "श" to 2
                "gy" -> return "ज्ञ" to 2
                "tr" -> return "त्र" to 2
                "ng" -> return "ंग" to 2
            }
        }
        return when (s[i]) {
            'k', 'q' -> "क" to 1
            'g' -> "ग" to 1
            'c' -> "क" to 1
            'j' -> "ज" to 1
            'z' -> "ज़" to 1
            't' -> "त" to 1
            'd' -> "द" to 1
            'n' -> "न" to 1
            'p' -> "प" to 1
            'f' -> "फ़" to 1
            'b' -> "ब" to 1
            'm' -> "म" to 1
            'y' -> "य" to 1
            'r' -> "र" to 1
            'l' -> "ल" to 1
            'v', 'w' -> "व" to 1
            's' -> "स" to 1
            'h' -> "ह" to 1
            'x' -> "क्स" to 1
            else -> null
        }
    }

    // Curated high-accuracy conversational Hindi/Hinglish dictionary
    private val HINGLISH_LEXICON: Map<String, String> = mapOf(
        // Story characters & common Indian names
        "sheru" to "शेरू",
        "raju" to "राजू",
        "priya" to "प्रिया",
        "aarav" to "आरव",
        "meera" to "मीरा",
        "kabir" to "कबीर",
        "vikram" to "विक्रम",
        "rohan" to "रोहन",
        "diya" to "दिया",
        "arjun" to "अर्जुन",
        "nisha" to "निशा",
        "dev" to "देव",
        "maya" to "माया",
        // Pronouns & people
        "main" to "मैं",
        "mein" to "में",
        "mai" to "मैं",
        "hum" to "हम",
        "ham" to "हम",
        "tum" to "तुम",
        "tu" to "तू",
        "aap" to "आप",
        "woh" to "वो",
        "wo" to "वो",
        "yeh" to "यह",
        "ye" to "ये",
        "mera" to "मेरा",
        "meri" to "मेरी",
        "mere" to "मेरे",
        "tera" to "तेरा",
        "teri" to "तेरी",
        "tumhara" to "तुम्हारा",
        "tumhari" to "तुम्हारी",
        "hamara" to "हमारा",
        "hamari" to "हमारी",
        "apna" to "अपना",
        "apni" to "अपनी",
        "apne" to "अपने",
        "uska" to "उसका",
        "uski" to "उसकी",
        "unka" to "उनका",
        "koi" to "कोई",
        "sab" to "सब",
        "sabhi" to "सभी",
        "kuch" to "कुछ",
        "kuchh" to "कुछ",
        "bhai" to "भाई",
        "bhaiya" to "भैया",
        "dost" to "दोस्त",
        "dosto" to "दोस्तों",
        "yaar" to "यार",
        "beta" to "बेटा",
        "beti" to "बेटी",
        "maa" to "माँ",
        "papa" to "पापा",
        "dada" to "दादा",
        "dadi" to "दादी",
        // Core grammar & particles
        "hai" to "है",
        "hain" to "हैं",
        "hoon" to "हूँ",
        "hun" to "हूँ",
        "ho" to "हो",
        "tha" to "था",
        "thi" to "थी",
        "the" to "थे",
        "hoga" to "होगा",
        "hogi" to "होगी",
        "honge" to "होंगे",
        "ka" to "का",
        "ki" to "की",
        "ke" to "के",
        "ko" to "को",
        "se" to "से",
        "ne" to "ने",
        "par" to "पर",
        "pe" to "पे",
        "tak" to "तक",
        "aur" to "और",
        "ya" to "या",
        "lekin" to "लेकिन",
        "magar" to "मगर",
        "kyunki" to "क्योंकि",
        "kyonki" to "क्योंकि",
        "isliye" to "इसलिए",
        "agar" to "अगर",
        "toh" to "तो",
        "to" to "तो",
        "bhi" to "भी",
        "hi" to "ही",
        "bas" to "बस",
        "sirf" to "सिर्फ़",
        "nahi" to "नहीं",
        "nahin" to "नहीं",
        "na" to "ना",
        "mat" to "मत",
        "haan" to "हाँ",
        "han" to "हाँ",
        "ji" to "जी",
        // Question words
        "kya" to "क्या",
        "kyun" to "क्यों",
        "kyon" to "क्यों",
        "kaise" to "कैसे",
        "kaisa" to "कैसा",
        "kaisi" to "कैसी",
        "kahan" to "कहाँ",
        "kaha" to "कहाँ",
        "kab" to "कब",
        "kaun" to "कौन",
        "kon" to "कौन",
        "kitna" to "कितना",
        "kitni" to "कितनी",
        "kitne" to "कितने",
        // Time & place
        "aaj" to "आज",
        "kal" to "कल",
        "ab" to "अब",
        "abhi" to "अभी",
        "phir" to "फिर",
        "fir" to "फिर",
        "pehle" to "पहले",
        "pahle" to "पहले",
        "baad" to "बाद",
        "hamesha" to "हमेशा",
        "kabhi" to "कभी",
        "jaldi" to "जल्दी",
        "der" to "देर",
        "subah" to "सुबह",
        "shaam" to "शाम",
        "raat" to "रात",
        "din" to "दिन",
        "waqt" to "वक़्त",
        "samay" to "समय",
        "yahan" to "यहाँ",
        "yaha" to "यहाँ",
        "wahan" to "वहाँ",
        "waha" to "वहाँ",
        "ghar" to "घर",
        "shehar" to "शहर",
        "gaon" to "गाँव",
        "duniya" to "दुनिया",
        "jagah" to "जगह",
        "rasta" to "रास्ता",
        // Common verbs
        "kar" to "कर",
        "karo" to "करो",
        "karna" to "करना",
        "karta" to "करता",
        "karti" to "करती",
        "karte" to "करते",
        "kiya" to "किया",
        "kiye" to "किए",
        "raha" to "रहा",
        "rahi" to "रही",
        "rahe" to "रहे",
        "gaya" to "गया",
        "gayi" to "गयी",
        "gaye" to "गए",
        "ja" to "जा",
        "jao" to "जाओ",
        "jana" to "जाना",
        "jaana" to "जाना",
        "aa" to "आ",
        "aao" to "आओ",
        "aana" to "आना",
        "aaya" to "आया",
        "aayi" to "आयी",
        "dekho" to "देखो",
        "dekh" to "देख",
        "dekhna" to "देखना",
        "dekha" to "देखा",
        "suno" to "सुनो",
        "sun" to "सुन",
        "sunna" to "सुनना",
        "bolo" to "बोलो",
        "bol" to "बोल",
        "bolna" to "बोलना",
        "batao" to "बताओ",
        "bata" to "बता",
        "batana" to "बताना",
        "chalo" to "चलो",
        "chal" to "चल",
        "chalna" to "चलना",
        "ruko" to "रुको",
        "ruk" to "रुक",
        "samajh" to "समझ",
        "samjhe" to "समझे",
        "samjho" to "समझो",
        "socho" to "सोचो",
        "soch" to "सोच",
        "mil" to "मिल",
        "mila" to "मिला",
        "milega" to "मिलेगा",
        "chahiye" to "चाहिए",
        "chahta" to "चाहता",
        "chahti" to "चाहती",
        "sakta" to "सकता",
        "sakti" to "सकती",
        "sakte" to "सकते",
        "khao" to "खाओ",
        "khana" to "खाना",
        "pina" to "पीना",
        "lena" to "लेना",
        "dena" to "देना",
        "do" to "दो",
        "lo" to "लो",
        // Common adjectives, greetings & expressions
        "namaste" to "नमस्ते",
        "namaskar" to "नमस्कार",
        "shukriya" to "शुक्रिया",
        "dhanyavaad" to "धन्यवाद",
        "dhanyawad" to "धन्यवाद",
        "maaf" to "माफ़",
        "sach" to "सच",
        "jhoot" to "झूठ",
        "theek" to "ठीक",
        "thik" to "ठीक",
        "accha" to "अच्छा",
        "acha" to "अच्छा",
        "acchi" to "अच्छी",
        "acche" to "अच्छे",
        "bura" to "बुरा",
        "bahut" to "बहुत",
        "bohot" to "बहुत",
        "zyada" to "ज़्यादा",
        "jyada" to "ज़्यादा",
        "kam" to "कम",
        "kaam" to "काम",
        "bada" to "बड़ा",
        "badi" to "बड़ी",
        "chota" to "छोटा",
        "chhoti" to "छोटी",
        "naya" to "नया",
        "nayi" to "नयी",
        "purana" to "पुराना",
        "asli" to "असली",
        "boss" to "बॉस",
        "khush" to "खुश",
        "udaas" to "उदास",
        "gussa" to "गुस्सा",
        "dar" to "डर",
        "daro" to "डरो",
        "himmat" to "हिम्मत",
        "jeet" to "जीत",
        "haar" to "हार",
        "kahani" to "कहानी",
        "baat" to "बात",
        "khabar" to "ख़बर",
        "paisa" to "पैसा",
        "paise" to "पैसे",
        "paani" to "पानी",
        "chai" to "चाय",
        "samosa" to "समोसा",
        "samose" to "समोसे",
        "waah" to "वाह",
        "wah" to "वाह",
        "arre" to "अरे",
        "are" to "अरे",
        "bilkul" to "बिल्कुल",
        "zaroor" to "ज़रूर",
        "jaroor" to "ज़रूर",
        "shayad" to "शायद",
        "pata" to "पता",
        "yaad" to "याद",
        "taiyar" to "तैयार",
        "shuru" to "शुरू",
        "khatam" to "ख़त्म",
        "madad" to "मदद",
        "baccho" to "बच्चों",
        "sher" to "शेर",
        "kutta" to "कुत्ता",
        "billi" to "बिल्ली",
        "haathi" to "हाथी",
        "bandar" to "बंदर",
        "jungle" to "जंगल"
    )
}
