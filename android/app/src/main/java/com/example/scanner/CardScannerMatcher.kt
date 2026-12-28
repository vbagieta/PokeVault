package com.example.scanner

import com.example.data.local.CardCatalogEntity
import com.example.data.local.SetEntity
import com.example.domain.model.cardNumberGroupKey
import kotlin.math.abs
import kotlin.math.min

enum class DetectedCardLanguage {
    EN,
    JA
}

data class ScoredCardMatch(
    val card: CardCatalogEntity,
    val score: Float,
    val isExactMatch: Boolean = true
)

data class ScanMatchResult(
    val matches: List<ScoredCardMatch>,
    val isConfidentSingleMatch: Boolean,
    val detectedNumber: String?,
    val isPromoDetected: Boolean = false,
    val detectedSetCode: String? = null,
    val detectedJpRarity: String? = null,
    val detectedLanguage: DetectedCardLanguage? = null
)

data class ParsedCornerData(
    val slashTokens: List<String>,
    val promoTokens: List<String>,
    val bareTokens: List<String>,
    val partialLeftSlashTokens: List<String> = emptyList(),
    val merged7DigitCandidates: List<String> = emptyList(),
    val specialExactCodes: List<String> = emptyList(),
    val isBlackStarPromo: Boolean = false,
    val setCodeCandidates: List<String> = emptyList(),
    val gluedEnSetCandidates: List<String> = emptyList(),
    val detectedJpRarity: String? = null,
    val detectedLanguage: DetectedCardLanguage? = null
) {
    val isEmpty: Boolean
        get() = slashTokens.isEmpty() &&
            promoTokens.isEmpty() &&
            bareTokens.isEmpty() &&
            partialLeftSlashTokens.isEmpty() &&
            merged7DigitCandidates.isEmpty() &&
            specialExactCodes.isEmpty()

    val primaryDisplay: String?
        get() = slashTokens.firstOrNull()
            ?: promoTokens.firstOrNull()
            ?: specialExactCodes.firstOrNull()
            ?: bareTokens.firstOrNull()
            ?: partialLeftSlashTokens.firstOrNull()

    fun allTokens(): List<String> =
        slashTokens + promoTokens + specialExactCodes + bareTokens + partialLeftSlashTokens
}

data class IndexedScannerCard(
    val card: CardCatalogEntity,
    val normDisp: String,
    val normLocal: String,
    val canonicalSlashes: List<String>,
    val compactDisp: String,
    val compactLocal: String,
    val canonicalLocal: String,
    val numericTail: String,
    val isPromoCard: Boolean,
    val isJp: Boolean,
    val isEn: Boolean,
    val setCodes: Set<String>,
    val normRarity: String
)

/**
 * Fast O(1) lookup index over ALL installed catalog cards (calibrated across all 119 sets & 19,674 cards in PokéVault).
 */
class ScannerCardIndex(
    val catalogCards: List<CardCatalogEntity>,
    sets: List<SetEntity> = emptyList()
) {
    private val setById: Map<String, SetEntity> = HashMap<String, SetEntity>(sets.size * 2).apply {
        for (set in sets) {
            put(set.setId, set)
        }
    }

    val entries: List<IndexedScannerCard> = catalogCards.map { card ->
        val rawDisp = card.displayNumber.trim()
        val normDisp = CardScannerMatcher.normalizeNumberToken(rawDisp)
        val normLocal = CardScannerMatcher.normalizeNumberToken(card.localId)

        // Support both single slash ("001/132", "055a/111", "R/RGB") and dual cards ("073/076 / 074/076")
        val canonicalSlashes = if (rawDisp.contains('/')) {
            rawDisp.split(" / ")
                .map { CardScannerMatcher.normalizeNumberToken(it) }
                .filter { it.contains('/') }
                .map { CardScannerMatcher.canonicalizeSlash(it) }
                .distinct()
        } else {
            emptyList()
        }

        val compactDisp = CardScannerMatcher.normalizeCompactCode(normDisp)
        val compactLocal = CardScannerMatcher.normalizeCompactCode(normLocal)
        val canonicalLocal = CardScannerMatcher.canonicalizeLocal(normLocal.substringBefore('/'))
        val numericTail = normLocal.filter { it.isDigit() }.trimStart('0').ifEmpty {
            if (normLocal.any { it == '0' }) "0" else ""
        }
        val isPromo = card.setCardCount == 0 && (
            card.rarity.contains("promo", ignoreCase = true) ||
                card.setName.contains("promo", ignoreCase = true) ||
                card.setId.contains("promo", ignoreCase = true) ||
                card.setId.endsWith("P", ignoreCase = false) ||
                normDisp.endsWith("-p") ||
                normDisp.endsWith("/p")
            ) || card.rarity.equals("Promo", ignoreCase = true) ||
            card.setId in PROMO_SET_IDS ||
            normDisp.endsWith("-p")

        val lang = card.language.trim().lowercase()
        val isJp = lang.startsWith("ja") || lang == "jp"
        val isEn = lang.startsWith("en")

        val codes = LinkedHashSet<String>(8)
        fun addCodeAndAliases(raw: String) {
            if (raw.isBlank()) return
            // Handle colon-separated gallery codes like "BRS:TG", "CRZ:GG", "HIF:SV"
            if (raw.contains(':')) {
                raw.split(':').forEach { part -> addCodeAndAliases(part) }
            }
            val clean = CardScannerMatcher.normalizeSetCode(raw)
            if (clean.isNotEmpty()) {
                codes.add(clean)
                val strippedJa = clean.removePrefix("ja").removePrefix("_").removeSuffix("jp")
                if (strippedJa.length >= 2) codes.add(strippedJa)
                PRINTED_TAG_ALIASES[clean]?.forEach { codes.add(it) }
            }
        }

        addCodeAndAliases(card.setId)
        setById[card.setId]?.let { setEntity ->
            addCodeAndAliases(setEntity.apiSetId)
            PRINTED_TAG_BY_SET_NAME[setEntity.name.trim().lowercase()]?.forEach { codes.add(it) }
        }
        PRINTED_TAG_BY_SET_NAME[card.setName.trim().lowercase()]?.forEach { codes.add(it) }
        if (card.apiCardId.contains('-')) {
            addCodeAndAliases(card.apiCardId.substringBefore('-'))
        }

        IndexedScannerCard(
            card = card,
            normDisp = normDisp,
            normLocal = normLocal,
            canonicalSlashes = canonicalSlashes,
            compactDisp = compactDisp,
            compactLocal = compactLocal,
            canonicalLocal = canonicalLocal,
            numericTail = numericTail,
            isPromoCard = isPromo,
            isJp = isJp,
            isEn = isEn,
            setCodes = codes,
            normRarity = card.rarity.trim().lowercase()
        )
    }

    val entryById: Map<String, IndexedScannerCard> = HashMap<String, IndexedScannerCard>(entries.size * 2).apply {
        for (e in this@ScannerCardIndex.entries) {
            put(e.card.cardId, e)
        }
    }

    val knownSetCodes: Set<String> = HashSet<String>().apply {
        for (e in this@ScannerCardIndex.entries) {
            addAll(e.setCodes)
        }
    }

    val setCodeLanguages: Map<String, Set<DetectedCardLanguage>> = HashMap<String, MutableSet<DetectedCardLanguage>>().apply {
        for (e in this@ScannerCardIndex.entries) {
            val lang = if (e.isJp) DetectedCardLanguage.JA else if (e.isEn) DetectedCardLanguage.EN else null
            if (lang != null) {
                for (code in e.setCodes) {
                    getOrPut(code) { HashSet(2) }.add(lang)
                }
            }
        }
    }

    val byCanonicalSlash: Map<String, List<IndexedScannerCard>> = HashMap<String, MutableList<IndexedScannerCard>>().apply {
        for (entry in this@ScannerCardIndex.entries) {
            for (key in entry.canonicalSlashes) {
                getOrPut(key) { ArrayList() }.add(entry)
            }
        }
    }

    val byCompactCode: Map<String, List<IndexedScannerCard>> = HashMap<String, MutableList<IndexedScannerCard>>().apply {
        for (entry in this@ScannerCardIndex.entries) {
            if (entry.compactDisp.isNotEmpty() && !entry.normDisp.contains('/')) {
                getOrPut(entry.compactDisp) { ArrayList() }.add(entry)
            }
            if (entry.compactLocal.isNotEmpty() && entry.compactLocal != entry.compactDisp) {
                getOrPut(entry.compactLocal) { ArrayList() }.add(entry)
            }
        }
    }

    val byCanonicalLocal: Map<String, List<IndexedScannerCard>> = HashMap<String, MutableList<IndexedScannerCard>>().apply {
        for (entry in this@ScannerCardIndex.entries) {
            val keys = LinkedHashSet<String>(4)
            if (entry.canonicalLocal.isNotEmpty()) keys.add(entry.canonicalLocal)
            for (slash in entry.canonicalSlashes) {
                val left = slash.substringBefore('/')
                if (left.isNotEmpty()) keys.add(left)
            }
            if (entry.isPromoCard && entry.numericTail.isNotEmpty()) {
                keys.add(entry.numericTail)
            }
            for (k in keys) {
                getOrPut(k) { ArrayList() }.add(entry)
            }
        }
    }

    companion object {
        private val PROMO_SET_IDS = setOf("MEP", "SVP", "SWSHP", "SMP", "SMAA", "SVP_JP", "MCD21", "MCD22", "MCD23", "MCD24", "MCD26")

        // Complete bi-directional aliases across SV, ME, SWSH, SM, MCD & JP modules
        private val PRINTED_TAG_ALIASES: Map<String, List<String>> = buildMap {
            fun link(a: String, b: String) {
                put(a, (get(a).orEmpty() + b).distinct())
                put(b, (get(b).orEmpty() + a).distinct())
            }
            // Scarlet & Violet EN
            link("sv01", "svi"); link("sv1", "svi")
            link("sv02", "pal"); link("sv2", "pal")
            link("sv03", "obf"); link("sv3", "obf")
            link("sv151", "mew"); link("sv3pt5", "mew")
            link("sv04", "par"); link("sv4", "par")
            link("svpaf", "paf"); link("sv4pt5", "paf")
            link("sv05", "tef"); link("sv5", "tef")
            link("sv06", "twm"); link("sv6", "twm")
            link("svsfa", "sfa"); link("sv6pt5", "sfa")
            link("sv07", "scr"); link("sv7", "scr")
            link("sv08", "ssp"); link("sv8", "ssp")
            link("svpre", "pre"); link("sv8pt5", "pre")
            link("sv09", "jtg"); link("sv9", "jtg")
            link("sv10", "dri")
            link("svblk", "blk"); link("zsv10pt5", "blk")
            link("svwht", "wht"); link("rsv10pt5", "wht")
            // Mega Evolution EN
            link("me01", "meg"); link("me1", "meg")
            link("me02", "pfl"); link("me2", "pfl")
            link("me03", "por"); link("me3", "por")
            link("me04", "cri"); link("me4", "cri")
            link("me05", "pbl"); link("me5", "pbl")
            link("me06", "dlr"); link("me6", "dlr")
            link("me30", "30c"); link("me30cc", "30c")
            link("meah", "asc")
            // McDonald's EN
            link("mcd21", "m21")
            link("mcd22", "m22")
            link("mcd23", "m23")
            link("mcd24", "m24")
            link("mcd26", "m26")
            // Sword & Shield EN
            link("swsh01", "ssh"); link("swsh1", "ssh")
            link("swsh02", "rcl"); link("swsh2", "rcl")
            link("swsh03", "daa"); link("swsh3", "daa")
            link("swshcpa", "cpa")
            link("swsh04", "viv"); link("swsh4", "viv")
            link("swshshf", "shf")
            link("swsh05", "bst"); link("swsh5", "bst")
            link("swsh06", "cre"); link("swsh6", "cre")
            link("swsh07", "evs"); link("swsh7", "evs")
            link("swshcel", "cel"); link("cel25", "cel")
            link("swsh08", "fst"); link("swsh8", "fst")
            link("swsh09", "brs"); link("swsh9", "brs")
            link("swsh10", "asr")
            link("swshpgo", "pgo")
            link("swsh11", "lor")
            link("swsh12", "sit")
            link("swshcrz", "crz"); link("swsh12pt5", "crz")
            link("swshp", "swsh"); link("swsd", "swsh")
        }

        private val PRINTED_TAG_BY_SET_NAME: Map<String, List<String>> = mapOf(
            "scarlet & violet base set" to listOf("svi"),
            "scarlet & violet" to listOf("svi"),
            "paldea evolved" to listOf("pal"),
            "obsidian flames" to listOf("obf"),
            "scarlet & violet 151" to listOf("mew"),
            "151" to listOf("mew"),
            "paradox rift" to listOf("par"),
            "paldean fates" to listOf("paf"),
            "temporal forces" to listOf("tef"),
            "twilight masquerade" to listOf("twm"),
            "shrouded fable" to listOf("sfa"),
            "stellar crown" to listOf("scr"),
            "surging sparks" to listOf("ssp"),
            "prismatic evolutions" to listOf("pre"),
            "journey together" to listOf("jtg"),
            "destined rivals" to listOf("dri"),
            "black bolt" to listOf("blk"),
            "white flare" to listOf("wht"),
            "mega evolution" to listOf("meg"),
            "phantasmal flames" to listOf("pfl"),
            "perfect order" to listOf("por"),
            "chaos rising" to listOf("cri"),
            "pitch black" to listOf("pbl"),
            "delta reign" to listOf("dlr"),
            "30th celebration" to listOf("30c"),
            "ascended heroes" to listOf("asc"),
            "mega evolution promo" to listOf("mep"),
            "mega evolution promos" to listOf("mep"),
            "scarlet & violet promo cards" to listOf("svp"),
            "sv black star promos" to listOf("svp")
        )
    }
}

object CardScannerMatcher {

    // Strip Illustrator credits and copyright lines (including OCR-mangled "02025 Pokćmon / Nintend<")
    private val ILLUS_FULL_LINE_REGEX = Regex("""^\s*[\.\-'"•\*]*\s*(?:illus(?:trator)?|ilus|i11us|lllus|mus)[\.,;:\s].*$""", RegexOption.IGNORE_CASE)
    private val ILLUS_INLINE_REGEX = Regex("""\b(?:illus(?:trator)?|ilus|i11us|lllus)\.?\s+[A-Za-z][A-Za-z\s'\-\.]*""", RegexOption.IGNORE_CASE)
    private val COPYRIGHT_INLINE_REGEX = Regex(
        """(?:©|\(c\)|[0O©]?(?:199\d|20[0-3]\d))\s*(?:pok[eéćëôó]mon|p[o0]k.{1,4}n)\b|\b(?:pok[eéćëôó]mon|nintend[o0c<]?|creatures|game\s*freak|wizards(?:\s+of\s+the\s+coast)?)\b\.?""",
        RegexOption.IGNORE_CASE
    )
    private val COPYRIGHT_YEAR_REGEX = Regex("""[©0O]?\s*(?:199\d|20[0-3]\d)\b""")
    private val HP_NOISE_REGEX = Regex("""\b(?:HP\s*[0-9OIl]{1,3}|[0-9OIl]{2,3}\s*HP)\b""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")

    // Full slash collector numbers (handles #, trailing a/b like 055a/111, punctuation noise around /, JP promos 001/SV.P, RGB Mew R/RGB)
    private val SLASH_NUMBER_REGEX = Regex(
        """#?([A-Za-z]{0,4}[0-9OIl|SBDZQG']{1,4}[abAB]?)\s*['",.\s]{0,2}[/\\|]\s*['",.\s]{0,2}([A-Za-z0-9OIl|SBDZQG',\.\-]{1,9})"""
    )
    // Comma-misread slash (e.g. "037,072" or "041,0730")
    private val COMMA_SLASH_REGEX = Regex(
        """\b([0-9OIl|]{2,3})\s*,\s*([0-9OIl|]{3,4})\b"""
    )
    // Partial left-slash where right side was clipped (e.g. "014/", "244/")
    private val PARTIAL_LEFT_SLASH_REGEX = Regex(
        """(?<![A-Za-z0-9])([0-9OIl|]{2,3})\s*/(?![A-Za-z0-9])"""
    )
    // 7-digit merged slash where '/' was misread as '4', '1', '7', or '0' (e.g. "0784162" -> "078/162", "2184162" -> "218/162")
    private val MERGED_7_DIGIT_SLASH_REGEX = Regex(
        """\b([0-9]{3})[4170]([0-9]{3})[0-9]?\b"""
    )
    // Special exact non-digit codes: Mew RGB ("R/RGB", "G/RGB", "B/RGB") & JP Energy codes ("FIR", "WAT", "LIG", "PSY", "GRA", "FIG", "DAR", "MET")
    private val RGB_SLASH_REGEX = Regex("""\b([RGB])\s*/\s*RGB\b""", RegexOption.IGNORE_CASE)
    private val JP_ENERGY_CODE_REGEX = Regex("""\b(FIR|WAT|LIG|PSY|GRA|FIG|DAR|MET)\b""")

    private val JP_PROMO_DENOM_REGEX = Regex(
        """^(?:SV-P|S-P|SM-P|XY-P|BW-P|M-P|L-P|DPT-P|DP-P|PCG-P|ADV-P|P)$""",
        RegexOption.IGNORE_CASE
    )

    // Prefixed promo codes without slash (supports trailing a/b like "XY67a", "SM103a")
    private val PROMO_NUMBER_REGEX = Regex(
        """\b(SWSH|SVP|MEP|SM|XY|BW|HGSS|DP|NP|WP|PR|PROMO|TG|GG|RC|SH|SL)(?:[\s\-\#\.\*★☆•·]{1,4}([0-9OIl|SBDZQ']{1,4}[abAB]?)|([0-9OIl|SBDZQ']{1,4}[abAB]?))\b""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_PROMO_REGEX = Regex(
        """\b([0-9OIl|]{1,4})[\s★☆•·]{0,3}PROMO\b""",
        RegexOption.IGNORE_CASE
    )

    // Black Star Promo text & curved-star OCR fragments ("PROMO", "ROMO", "PRMO").
    // Note: bare ★/☆/* is only treated as Black Star Promo when NO standard NNN/MMM set slash is present!
    private val BLACK_STAR_WORD_REGEX = Regex(
        """\b(?:promo|black\s*star|romo|prmo|p\s*r\s*o\s*m\s*o|r\s*o\s*m\s*o|p\s*r\s*o\s*m)\b""",
        RegexOption.IGNORE_CASE
    )
    private val STAR_GLYPH_REGEX = Regex("""[★☆✦✧]""")
    private val BLACK_STAR_PREFIXES = setOf("SWSH", "SVP", "MEP", "PR", "NP", "WP", "HGSS")

    // Multi-letter Japanese rarity codes (also matches when glued right after denominator digits like "205/165SAR" or "205/16S2SAR", plus ACE)
    private val JP_MULTI_RARITY_REGEX = Regex(
        """(?:(?<=\d)|\b)(SAR|CSR|CHR|SSR|BWR|MUR|RRR|RR|AR|SR|UR|HR|TR|MA|ACE)\b"""
    )
    // Gold JP Ultra Rare common OCR misreads right after slash ("092/062 un", "099/071 ua")
    private val JP_GOLD_UR_MISREAD_REGEX = Regex(
        """[0-9OIl|']{1,4}\s*[/\\|]\s*[0-9OIl|',]{2,4}\s+(un|ua)\b""",
        RegexOption.IGNORE_CASE
    )
    // Single-letter Japanese rarity codes (both uppercase & lowercase c/u, uppercase R/S/K/A) right after slash when EN is absent
    private val JP_SINGLE_RARITY_AFTER_SLASH_REGEX = Regex(
        """[0-9OIl|']{1,4}\s*[/\\|]\s*[0-9OIl|',]{2,4}\s+([CcUuRSKA])\b"""
    )

    // Spaced set tag + language ("MEG EN", "30C EN", "JTG EN")
    private val SET_TAG_WITH_LANG_REGEX = Regex(
        """\b([A-Za-z0-9]{2,5})\s+(EN|JP|JA)\b""",
        RegexOption.IGNORE_CASE
    )
    // Glued split-badge set tag + EN ("MEGEN", "PFLENI", "IM26EN", "CRIEN", "MEWEN", "MEPEN", "MEEEN", "30CEN", "POREH", "TEFtN")
    private val GLUED_EN_BADGE_REGEX = Regex(
        """\b[I1l|]?([A-Za-z0-9]{2,4})(?:EN|EH|tN)[I1l|]?\b"""
    )
    private val STANDALONE_EN_BADGE_REGEX = Regex("""\bEN\b""")

    private val ALPHANUMERIC_SET_TAG_REGEX = Regex(
        """\b(?:[A-Za-z][A-Za-z0-9]{1,4}|[0-9]{1,2}[A-Za-z]{1,3})\b"""
    )

    private val SET_CODE_NOISE = setOf(
        "en", "jp", "ja", "zh", "cn", "promo", "romo", "prmo", "black", "star",
        "hp", "ex", "gx", "vmax", "vstar", "basic", "stage", "restored", "trainer",
        "item", "supporter", "stadium", "tool", "energy", "ace", "spec", "illus",
        "ilus", "pokemon", "the", "1st", "rgb"
    )

    private val JP_RARITY_LOWER_SET = setOf(
        "sar", "csr", "chr", "ssr", "bwr", "mur", "rrr", "rr", "ar", "sr", "ur", "hr", "tr", "ma", "ace"
    )

    // Maps printed Japanese rarity abbreviations to exact rarity strings stored in PokéVault's card_info.json
    private val JP_CODE_TO_DB_RARITIES: Map<String, Set<String>> = mapOf(
        "c" to setOf("c", "common"),
        "u" to setOf("u", "uncommon"),
        "r" to setOf("r", "rare", "holo rare"),
        "rr" to setOf("rr", "double rare"),
        "rrr" to setOf("rrr", "triple rare"),
        "ar" to setOf("ar", "art rare"),
        "sar" to setOf("sar", "special art rare"),
        "sr" to setOf("sr", "super rare"),
        "ur" to setOf("ur", "ultra rare"),
        "hr" to setOf("hr", "hyper rare"),
        "mur" to setOf("mur", "mega ultra rare"),
        "ma" to setOf("ma", "mega attack rare"),
        "bwr" to setOf("bwr", "black white rare"),
        "ace" to setOf("ace", "ace rare", "ace spec rare"),
        "s" to setOf("s", "shiny rare"),
        "ssr" to setOf("ssr", "shiny secret rare"),
        "csr" to setOf("csr", "character super rare"),
        "chr" to setOf("chr", "character rare")
    )

    private val ZERO_PADDED_NUMBER_REGEX = Regex("""(?<![A-Za-z0-9/\\\-])(0[0-9OIl]{1,3})(?![A-Za-z0-9/\\\-])""")
    private val STANDALONE_NUMBER_REGEX = Regex("""(?<![A-Za-z0-9/\\\-])([0-9OIl]{1,4})(?![A-Za-z0-9/\\\-])""")

    private val TRAILING_RARITY_ON_DENOM_REGEX = Regex("""^([0-9OIl|SBDZQG',]{2,4}?)([0-9]?(?:SAR|CSR|CHR|SSR|BWR|MUR|RRR|RR|AR|SR|UR|HR|ACE))$""", RegexOption.IGNORE_CASE)
    private val MIXED_ALPHA_NUMERIC_REGEX = Regex("""^([A-Z]{1,4})([0-9OIl|SBDZQG']{1,4})([AB]?)$""")
    private val ALPHA_PREFIX_DIGITS_REGEX = Regex("""^([a-z]+)0*(\d+[ab]?)$""")

    internal fun stripIgnoredLines(rawText: String): String {
        if (rawText.isBlank()) return ""
        val keptLines = ArrayList<String>()
        for (line in rawText.lineSequence()) {
            var cleaned = line.trim()
            if (cleaned.isEmpty()) continue
            if (ILLUS_FULL_LINE_REGEX.matches(cleaned)) continue
            cleaned = ILLUS_INLINE_REGEX.replace(cleaned, " ")
            cleaned = COPYRIGHT_INLINE_REGEX.replace(cleaned, " ")
            cleaned = cleaned.replace(COPYRIGHT_YEAR_REGEX, " ")
            cleaned = cleaned.replace(WHITESPACE_REGEX, " ").trim()
            if (cleaned.isNotEmpty() && cleaned.any { it.isLetterOrDigit() || it in setOf('★', '☆', '✦', '✧') }) {
                keptLines.add(cleaned)
            }
        }
        return keptLines.joinToString("\n")
    }

    fun parseNumberTokens(
        rawText: String,
        visualBlackStarDetected: Boolean = false
    ): ParsedCornerData {
        if (rawText.isBlank()) {
            return ParsedCornerData(emptyList(), emptyList(), emptyList(), isBlackStarPromo = visualBlackStarDetected)
        }

        val withoutIgnored = stripIgnoredLines(rawText)
        if (withoutIgnored.isBlank()) {
            return ParsedCornerData(emptyList(), emptyList(), emptyList(), isBlackStarPromo = visualBlackStarDetected)
        }

        val cleaned = withoutIgnored
            .replace(COPYRIGHT_YEAR_REGEX, " ")
            .replace(HP_NOISE_REGEX, " ")

        val slashSet = LinkedHashSet<String>()
        val promoSet = LinkedHashSet<String>()
        val bareSet = LinkedHashSet<String>()
        val partialSlashSet = LinkedHashSet<String>()
        val merged7Set = LinkedHashSet<String>()
        val specialSet = LinkedHashSet<String>()
        val setCodeSet = LinkedHashSet<String>()
        val gluedEnCandidates = LinkedHashSet<String>()

        var hasPromoWord = BLACK_STAR_WORD_REGEX.containsMatchIn(cleaned)
        val hasStarGlyph = STAR_GLYPH_REGEX.containsMatchIn(cleaned)
        var hasEnBadge = STANDALONE_EN_BADGE_REGEX.containsMatchIn(cleaned)
        var hasExplicitJpSignal = false

        // 1. Spaced set tag + explicit language badge ("MEG EN", "30C EN", "JTG EN")
        SET_TAG_WITH_LANG_REGEX.findAll(cleaned).forEach { match ->
            val rawTag = match.groupValues[1]
            val lang = match.groupValues[2].uppercase()
            if (lang == "EN") hasEnBadge = true
            if (lang == "JP" || lang == "JA") hasExplicitJpSignal = true
            if (rawTag.any { it.isLetter() }) {
                val code = normalizeSetCode(rawTag)
                if (code.length in 2..5 && code !in SET_CODE_NOISE && code !in JP_RARITY_LOWER_SET) {
                    setCodeSet.add(code)
                    addSetCodeOcrVariants(code, setCodeSet)
                }
            }
        }

        // 2. Glued split-badge set tag + EN ("MEGEN", "PFLENI", "IM26EN", "CRIEN", "MEWEN", "30CEN", "POREH", "TEFtN")
        GLUED_EN_BADGE_REGEX.findAll(cleaned).forEach { match ->
            val candidate = normalizeSetCode(match.groupValues[1])
            if (candidate.length in 2..4 && candidate !in SET_CODE_NOISE) {
                gluedEnCandidates.add(candidate)
                addSetCodeOcrVariants(candidate, gluedEnCandidates)
            }
        }

        // 3. Japanese Rarity text codes
        val multiJpRarity = JP_MULTI_RARITY_REGEX.find(cleaned)?.groupValues?.get(1)?.uppercase()
            ?: if (JP_GOLD_UR_MISREAD_REGEX.containsMatchIn(cleaned)) "UR" else null
        val singleJpRarity = if (multiJpRarity == null && !hasEnBadge) {
            JP_SINGLE_RARITY_AFTER_SLASH_REGEX.find(cleaned)?.groupValues?.get(1)?.uppercase()
        } else null
        var detectedJpRarity = multiJpRarity ?: singleJpRarity
        if (detectedJpRarity != null) {
            hasExplicitJpSignal = true
        }

        // 4. Standalone alphanumeric set tags ("MEG", "30C", "M15", "m2a", "M1L", "SV8a", "svla")
        ALPHANUMERIC_SET_TAG_REGEX.findAll(cleaned).forEach { match ->
            val code = normalizeSetCode(match.groupValues[0])
            if (code.length in 2..5 && code !in SET_CODE_NOISE && code !in JP_RARITY_LOWER_SET) {
                setCodeSet.add(code)
                addSetCodeOcrVariants(code, setCodeSet)
            }
        }

        // 5. Special exact codes ("R/RGB", "G/RGB", "B/RGB", and JP Energies "WAT", "FIR", "LIG", ...)
        RGB_SLASH_REGEX.findAll(cleaned).forEach { match ->
            specialSet.add("${match.groupValues[1].uppercase()}/RGB")
        }

        // 6. Full slash collector numbers ("214/434", "055a/111", "001/SV.P", "001/1920", "205/16S2SAR", "166/14,7", "099/07'")
        var hasStandardNumericSlash = false
        SLASH_NUMBER_REGEX.findAll(cleaned).forEach { match ->
            val leftRaw = match.groupValues[1].trim()
            var rightRaw = match.groupValues[2].trim()

            // Peel off JP rarity glued onto denominator (e.g. "16S2SAR" -> denom "16S", rarity "SAR")
            val gluedRar = TRAILING_RARITY_ON_DENOM_REGEX.matchEntire(rightRaw)
            if (gluedRar != null) {
                rightRaw = gluedRar.groupValues[1]
                val rar = gluedRar.groupValues[2].trimStart { it.isDigit() }.uppercase()
                if (detectedJpRarity == null && rar.isNotEmpty()) {
                    detectedJpRarity = rar
                    hasExplicitJpSignal = true
                }
            }

            val left = parseLeftSlashToken(leftRaw)
            val rightNormalizedPromo = rightRaw.uppercase().replace('.', '-')
            val right = when {
                JP_PROMO_DENOM_REGEX.matches(rightNormalizedPromo) -> rightNormalizedPromo
                rightRaw.any { it.isLetter() && it.uppercaseChar() !in setOf('O', 'I', 'L', 'Q', 'D', 'S', 'B', 'Z', 'G') } -> {
                    parseLeftSlashToken(rightRaw.replace(",", ""))
                }
                else -> {
                    var digits = fixOcrDigits(rightRaw.replace(",", ""))
                    // Strip glued 4th rarity circle/diamond/star digit (no Pokémon set has >= 1000 cards!)
                    if (digits.length == 4 && digits.all { it.isDigit() }) {
                        digits = digits.take(3)
                    }
                    digits
                }
            }

            if (left.any { it.isDigit() } && (right.any { it.isDigit() } || JP_PROMO_DENOM_REGEX.matches(right))) {
                slashSet.add("$left/$right")
                if (JP_PROMO_DENOM_REGEX.matches(right)) {
                    hasPromoWord = true
                    hasExplicitJpSignal = true
                } else {
                    hasStandardNumericSlash = true
                }
            }
        }

        // Comma-misread slash ("037,072", "041,0730")
        COMMA_SLASH_REGEX.findAll(cleaned).forEach { match ->
            val l = fixOcrDigits(match.groupValues[1])
            var r = fixOcrDigits(match.groupValues[2])
            if (r.length == 4 && r.all { it.isDigit() }) r = r.take(3)
            if (l.any { it.isDigit() } && r.any { it.isDigit() }) {
                slashSet.add("$l/$r")
                hasStandardNumericSlash = true
            }
        }

        // 7-digit merged slash candidates ("0784162" -> "078/162", "2184162" -> "218/162")
        MERGED_7_DIGIT_SLASH_REGEX.findAll(cleaned).forEach { match ->
            merged7Set.add("${match.groupValues[1]}/${match.groupValues[2]}")
        }

        // Partial left slash ("014/", "244/")
        if (slashSet.isEmpty()) {
            PARTIAL_LEFT_SLASH_REGEX.findAll(cleaned).forEach { match ->
                val l = fixOcrDigits(match.groupValues[1])
                if (l.any { it.isDigit() }) partialSlashSet.add(l)
            }
        }

        // 7. Prefixed promo codes ("SWSH284", "SVP 049", "MEP 012", "XY67a", "SM103a")
        PROMO_NUMBER_REGEX.findAll(cleaned).forEach { match ->
            val prefix = match.groupValues[1].uppercase()
            val rawNum = match.groupValues[2].ifEmpty { match.groupValues[3] }
            val trailLetter = rawNum.lastOrNull()?.lowercaseChar()?.takeIf { it == 'a' || it == 'b' }
            val coreDigits = if (trailLetter != null) rawNum.dropLast(1) else rawNum
            val num = fixOcrDigits(coreDigits) + (trailLetter?.toString() ?: "")
            if (num.any { it.isDigit() }) {
                if (prefix == "PROMO") {
                    hasPromoWord = true
                    bareSet.add(num)
                } else {
                    if (prefix in BLACK_STAR_PREFIXES) {
                        hasPromoWord = true
                    }
                    promoSet.add("$prefix$num")
                }
            }
        }

        TRAILING_PROMO_REGEX.findAll(cleaned).forEach { match ->
            val num = fixOcrDigits(match.groupValues[1])
            if (num.any { it.isDigit() }) {
                hasPromoWord = true
                bareSet.add(num)
            }
        }

        // 8. Zero-padded & standalone numbers
        ZERO_PADDED_NUMBER_REGEX.findAll(cleaned).forEach { match ->
            val num = fixOcrDigits(match.groupValues[1])
            val intVal = num.toIntOrNull()
            if (intVal != null && intVal in 1..9999) {
                bareSet.add(num)
            }
        }

        if (slashSet.isEmpty() && promoSet.isEmpty() && bareSet.isEmpty()) {
            STANDALONE_NUMBER_REGEX.findAll(cleaned).forEach { match ->
                val num = fixOcrDigits(match.groupValues[1])
                val intVal = num.toIntOrNull()
                if (intVal != null && intVal in 1..9999) {
                    bareSet.add(num)
                }
            }
        }

        // JP Energy 3-letter codes when no numeric card number is present
        if (slashSet.isEmpty() && promoSet.isEmpty() && bareSet.isEmpty()) {
            JP_ENERGY_CODE_REGEX.findAll(cleaned).forEach { match ->
                specialSet.add(match.groupValues[1].uppercase())
            }
        }

        // Black Star Promo flag: avoid false positive when an ordinary standard-set card ("098/189 ★") has a star glyph!
        val isBlackStarPromo = hasPromoWord ||
            ((visualBlackStarDetected || hasStarGlyph) && !hasStandardNumericSlash)

        val resolvedLanguage = when {
            hasExplicitJpSignal && !hasEnBadge -> DetectedCardLanguage.JA
            multiJpRarity != null -> DetectedCardLanguage.JA
            hasEnBadge -> DetectedCardLanguage.EN
            else -> null
        }

        return ParsedCornerData(
            slashTokens = slashSet.toList(),
            promoTokens = promoSet.toList(),
            bareTokens = bareSet.toList(),
            partialLeftSlashTokens = partialSlashSet.toList(),
            merged7DigitCandidates = merged7Set.toList(),
            specialExactCodes = specialSet.toList(),
            isBlackStarPromo = isBlackStarPromo,
            setCodeCandidates = setCodeSet.toList(),
            gluedEnSetCandidates = gluedEnCandidates.toList(),
            detectedJpRarity = detectedJpRarity,
            detectedLanguage = resolvedLanguage
        )
    }

    private fun parseLeftSlashToken(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2 && (trimmed.last() == 'a' || trimmed.last() == 'b' || trimmed.last() == 'A' || trimmed.last() == 'B')) {
            val head = trimmed.dropLast(1)
            if (head.all { it.isDigit() || it in setOf('O', 'I', 'L', '|', 'S', 'B', 'D', 'Z', 'Q', 'G', '\'') }) {
                return fixOcrDigits(head) + trimmed.last().lowercaseChar()
            }
        }
        return fixMixedAlphaNumericToken(trimmed.uppercase())
    }

    private fun addSetCodeOcrVariants(code: String, target: MutableSet<String>) {
        if (code.length in 2..5) {
            if (code.contains('l')) target.add(code.replace('l', '1'))
            if (code.contains('1')) target.add(code.replace('1', 'l'))
            if (code.endsWith('5')) target.add(code.dropLast(1) + "s")
            if (code.endsWith('s')) target.add(code.dropLast(1) + "5")
            if (code.endsWith('0')) target.add(code.dropLast(1) + "o")
            if (code.endsWith('1')) target.add(code.dropLast(1) + "i")
        }
    }

    fun extractNumberCandidates(rawText: String): List<String> = parseNumberTokens(rawText).allTokens()

    fun matchByNumber(
        rawText: String,
        catalogCards: List<CardCatalogEntity>,
        sets: List<SetEntity> = emptyList(),
        visualBlackStarDetected: Boolean = false
    ): ScanMatchResult {
        if (catalogCards.isEmpty()) return ScanMatchResult(emptyList(), false, null)
        return matchByNumber(rawText, ScannerCardIndex(catalogCards, sets), visualBlackStarDetected)
    }

    fun matchByNumber(
        rawText: String,
        index: ScannerCardIndex,
        visualBlackStarDetected: Boolean = false
    ): ScanMatchResult {
        if (index.entries.isEmpty()) return ScanMatchResult(emptyList(), false, null)

        val parsed = parseNumberTokens(rawText, visualBlackStarDetected)

        // Validate glued "SET+EN" tokens (e.g. "MEGEN", "PFLENI", "IM26EN", "30CEN", "MEPEN") against knownSetCodes!
        val confirmedGluedEnCodes = parsed.gluedEnSetCandidates
            .filter { it in index.knownSetCodes }
            .toSet()

        val confirmedSetCodes = (parsed.setCodeCandidates.filter { it in index.knownSetCodes } + confirmedGluedEnCodes)
            .toSet()

        val hasGluedEn = confirmedGluedEnCodes.isNotEmpty()
        var effectivePromo = parsed.isBlackStarPromo ||
            confirmedSetCodes.any { it in setOf("svp", "mep", "swsh", "smp") }

        val inferredLanguage: DetectedCardLanguage? = when {
            parsed.detectedLanguage != null -> parsed.detectedLanguage
            hasGluedEn -> DetectedCardLanguage.EN
            confirmedSetCodes.size == 1 -> index.setCodeLanguages[confirmedSetCodes.first()]?.singleOrNull()
            else -> null
        }

        if (parsed.isEmpty) {
            return ScanMatchResult(emptyList(), false, null)
        }

        val collected = LinkedHashMap<String, ScoredCardMatch>()
        var matchedDisplayNumber: String? = parsed.primaryDisplay

        // Priority 0: Special exact non-digit codes ("R/RGB", "WAT", "FIR", ...)
        for (spec in parsed.specialExactCodes) {
            val norm = normalizeNumberToken(spec)
            if (norm.contains('/')) {
                for (entry in index.byCanonicalSlash[canonicalizeSlash(norm)].orEmpty()) {
                    putHigher(collected, entry.card, 105f, isExact = true)
                }
            } else {
                for (entry in index.byCompactCode[normalizeCompactCode(norm)].orEmpty()) {
                    putHigher(collected, entry.card, 105f, isExact = true)
                }
            }
        }

        // Priority 1: Full slash numbers + validated 7-digit merged slash ("2184162" -> "218/162")
        val allSlashQueries = ArrayList<String>(parsed.slashTokens.size + parsed.merged7DigitCandidates.size)
        allSlashQueries.addAll(parsed.slashTokens)
        for (m7 in parsed.merged7DigitCandidates) {
            val canon7 = canonicalizeSlash(normalizeNumberToken(m7))
            if (index.byCanonicalSlash.containsKey(canon7)) {
                allSlashQueries.add(m7)
                if (matchedDisplayNumber == null || parsed.slashTokens.isEmpty()) {
                    matchedDisplayNumber = m7
                }
            }
        }

        if (allSlashQueries.isNotEmpty()) {
            for (rawSlash in allSlashQueries) {
                val norm = normalizeNumberToken(rawSlash)
                val canonical = canonicalizeSlash(norm)
                val exactHits = index.byCanonicalSlash[canonical].orEmpty()
                for (entry in exactHits) {
                    val exactStringBonus = if (entry.normDisp == norm) 5f else 0f
                    putHigher(collected, entry.card, 100f + exactStringBonus, isExact = true)
                }
            }

            // Targeted 3 <-> 8 OCR confusion recovery (most common digit misread on small cards).
            // Runs when no exact hit exists, OR when a confirmed set code was detected but none of the exact hits belong to it.
            val hasHitInConfirmedSet = confirmedSetCodes.isNotEmpty() && collected.values.any { m ->
                index.entryById[m.card.cardId]?.setCodes?.any { it in confirmedSetCodes } == true
            }
            if (collected.isEmpty() || (confirmedSetCodes.isNotEmpty() && !hasHitInConfirmedSet)) {
                for (rawSlash in allSlashQueries) {
                    val canonical = canonicalizeSlash(normalizeNumberToken(rawSlash))
                    for (variant in generateThreeEightVariants(canonical)) {
                        val hits = index.byCanonicalSlash[variant].orEmpty()
                        for (entry in hits) {
                            putHigher(collected, entry.card, 94f, isExact = false)
                        }
                    }
                }
            }

            if (collected.isEmpty()) {
                for (rawSlash in allSlashQueries) {
                    val norm = normalizeNumberToken(rawSlash)
                    val qLeft = canonicalizeLocal(norm.substringBefore('/'))
                    val qRight = canonicalizeLocal(norm.substringAfter('/'))
                    for (entry in index.entries) {
                        for (cSlash in entry.canonicalSlashes) {
                            if (abs(cSlash.length - (qLeft.length + 1 + qRight.length)) <= 1 &&
                                levenshtein(cSlash, "$qLeft/$qRight") == 1
                            ) {
                                putHigher(collected, entry.card, 84f, isExact = false)
                            } else {
                                val cLeft = cSlash.substringBefore('/')
                                val cRight = cSlash.substringAfter('/')
                                if (qLeft == cLeft && abs(qRight.length - cRight.length) <= 1 && levenshtein(qRight, cRight) == 1) {
                                    putHigher(collected, entry.card, 80f, isExact = false)
                                }
                            }
                        }
                    }
                }
            }

            if (collected.isEmpty()) {
                for (rawSlash in allSlashQueries) {
                    val leftCanon = canonicalizeLocal(normalizeNumberToken(rawSlash).substringBefore('/'))
                    for (entry in index.byCanonicalLocal[leftCanon].orEmpty()) {
                        putHigher(collected, entry.card, 65f, isExact = false)
                    }
                }
            }
        }

        // Priority 2: Prefixed promo codes ("SWSH284", "SVP049", "XY67a")
        if (collected.isEmpty() && parsed.promoTokens.isNotEmpty()) {
            for (rawPromo in parsed.promoTokens) {
                val norm = normalizeNumberToken(rawPromo)
                val compact = normalizeCompactCode(norm)
                for (entry in index.byCompactCode[compact].orEmpty()) {
                    val exactBonus = if (entry.normDisp == norm || entry.normLocal == norm) 5f else 0f
                    putHigher(collected, entry.card, 100f + exactBonus, isExact = true)
                }
            }

            if (collected.isEmpty()) {
                for (rawPromo in parsed.promoTokens) {
                    val compact = normalizeCompactCode(normalizeNumberToken(rawPromo))
                    for (variant in generateThreeEightVariants(compact)) {
                        for (entry in index.byCompactCode[variant].orEmpty()) {
                            putHigher(collected, entry.card, 92f, isExact = false)
                        }
                    }
                }
            }

            if (collected.isEmpty()) {
                for (rawPromo in parsed.promoTokens) {
                    val compact = normalizeCompactCode(normalizeNumberToken(rawPromo))
                    if (compact.length < 4) continue
                    for (entry in index.entries) {
                        val candidate = entry.compactDisp.ifEmpty { entry.compactLocal }
                        if (candidate.length >= 4 && abs(candidate.length - compact.length) <= 1 && levenshtein(candidate, compact) == 1) {
                            putHigher(collected, entry.card, 80f, isExact = false)
                        }
                    }
                }
            }
        }

        // Priority 3: Standalone / bare collector or promo numbers ("049", "114", "118") + partial left slash ("014/")
        val bareAndPartial = parsed.bareTokens + parsed.partialLeftSlashTokens
        if ((collected.isEmpty() || parsed.promoTokens.isNotEmpty()) && bareAndPartial.isNotEmpty()) {
            for (rawBare in bareAndPartial) {
                val norm = normalizeNumberToken(rawBare)
                val canonical = canonicalizeLocal(norm)
                for (entry in index.byCanonicalLocal[canonical].orEmpty()) {
                    if (collected.isNotEmpty() && confirmedSetCodes.isNotEmpty() && entry.setCodes.none { it in confirmedSetCodes }) {
                        continue
                    }
                    val score = when {
                        entry.normDisp == norm || entry.normLocal == norm -> 96f
                        entry.isPromoCard && entry.numericTail == canonical -> 92f
                        else -> 88f
                    }
                    putHigher(collected, entry.card, score, isExact = rawBare in parsed.bareTokens)
                }
            }
            val hasBareInConfirmedSet = confirmedSetCodes.isNotEmpty() && collected.values.any { m ->
                index.entryById[m.card.cardId]?.setCodes?.any { it in confirmedSetCodes } == true
            }
            if (collected.isEmpty() || (confirmedSetCodes.isNotEmpty() && !hasBareInConfirmedSet)) {
                for (rawBare in bareAndPartial) {
                    val canonical = canonicalizeLocal(normalizeNumberToken(rawBare))
                    for (variant in generateThreeEightVariants(canonical)) {
                        for (entry in index.byCanonicalLocal[variant].orEmpty()) {
                            putHigher(collected, entry.card, 86f, isExact = false)
                        }
                    }
                }
            }
        }

        if (collected.isEmpty()) {
            return ScanMatchResult(
                matches = emptyList(),
                isConfidentSingleMatch = false,
                detectedNumber = matchedDisplayNumber,
                isPromoDetected = effectivePromo,
                detectedSetCode = confirmedSetCodes.firstOrNull()?.uppercase(),
                detectedJpRarity = parsed.detectedJpRarity,
                detectedLanguage = inferredLanguage
            )
        }

        var working = collected.values.toList()

        // 1. Hard filter by language (EN immediately removes JP; JP rarity / JP set immediately keeps only JP)
        when (inferredLanguage) {
            DetectedCardLanguage.EN -> {
                val nonJp = working.filter { index.entryById[it.card.cardId]?.isJp == false }
                if (nonJp.isNotEmpty()) working = nonJp
            }
            DetectedCardLanguage.JA -> {
                val jpOnly = working.filter { index.entryById[it.card.cardId]?.isJp == true }
                if (jpOnly.isNotEmpty()) working = jpOnly
            }
            null -> Unit
        }

        // 2. Hard filter to Promo cards when Black Star Promo emblem / text / prefix is detected
        if (effectivePromo) {
            val promoOnly = working.filter { index.entryById[it.card.cardId]?.isPromoCard == true }
            if (promoOnly.isNotEmpty()) working = promoOnly
        }

        // 3. Hard filter strictly to the detected set code (e.g. "m2a", "MEG", "30C", "PFL") when matching cards exist in that set
        if (confirmedSetCodes.isNotEmpty()) {
            val inDetectedSet = working.filter { match ->
                val entry = index.entryById[match.card.cardId]
                entry != null && entry.setCodes.any { it in confirmedSetCodes }
            }
            if (inDetectedSet.isNotEmpty()) {
                working = inDetectedSet
            }
        }

        // 4. Boost confirmed set tag (+50f) & mapped PokéVault DB rarity (+20f)
        val expectedDbRarities = parsed.detectedJpRarity?.lowercase()?.let { JP_CODE_TO_DB_RARITIES[it] ?: setOf(it) }
        val boosted = working.map { match ->
            val entry = index.entryById[match.card.cardId]
            var bonus = 0f
            if (entry != null) {
                if (confirmedSetCodes.isNotEmpty() && entry.setCodes.any { it in confirmedSetCodes }) {
                    bonus += 50f
                }
                if (expectedDbRarities != null && entry.normRarity in expectedDbRarities) {
                    bonus += 20f
                }
            }
            if (bonus > 0f) match.copy(score = match.score + bonus) else match
        }

        val sorted = boosted.sortedWith(
            compareByDescending<ScoredCardMatch> { it.score }
                .thenBy { it.card.language.lowercase() }
                .thenBy { it.card.setName.lowercase() }
                .thenBy { it.card.name.lowercase() }
        )

        val matchedSetCodeDisplay = if (confirmedSetCodes.isNotEmpty()) {
            sorted.firstOrNull()
                ?.let { index.entryById[it.card.cardId]?.setCodes?.firstOrNull { c -> c in confirmedSetCodes } }
                ?.uppercase()
                ?: confirmedSetCodes.first().uppercase()
        } else null

        // Auto-open immediately when there is only 1 result OR when all results are print variants of the exact same card in the same set
        val distinctCardGroups = sorted.map { it.card.setId to it.card.cardNumberGroupKey() }.distinct()
        val isSingleCardOrSameCardVariants = distinctCardGroups.size == 1

        return ScanMatchResult(
            matches = sorted,
            isConfidentSingleMatch = isSingleCardOrSameCardVariants,
            detectedNumber = matchedDisplayNumber,
            isPromoDetected = effectivePromo,
            detectedSetCode = matchedSetCodeDisplay,
            detectedJpRarity = parsed.detectedJpRarity,
            detectedLanguage = inferredLanguage
        )
    }

    /**
     * Generates single- and double-substitution variants swapping '3' <-> '8' (the most frequent OCR digit confusion).
     */
    internal fun generateThreeEightVariants(token: String): List<String> {
        val positions = ArrayList<Int>(4)
        for (i in token.indices) {
            if (token[i] == '3' || token[i] == '8') {
                positions.add(i)
            }
        }
        if (positions.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        val chars = token.toCharArray()
        // Single-digit 3 <-> 8 swaps
        for (pos in positions) {
            val orig = chars[pos]
            chars[pos] = if (orig == '3') '8' else '3'
            out.add(String(chars))
            chars[pos] = orig
        }
        // Double-digit 3 <-> 8 swaps (when 2..4 positions exist, e.g. "083/183")
        if (positions.size in 2..4) {
            for (i in 0 until positions.size) {
                for (j in i + 1 until positions.size) {
                    val p1 = positions[i]
                    val p2 = positions[j]
                    val o1 = chars[p1]
                    val o2 = chars[p2]
                    chars[p1] = if (o1 == '3') '8' else '3'
                    chars[p2] = if (o2 == '3') '8' else '3'
                    out.add(String(chars))
                    chars[p1] = o1
                    chars[p2] = o2
                }
            }
        }
        return out.toList()
    }

    private fun putHigher(
        map: MutableMap<String, ScoredCardMatch>,
        card: CardCatalogEntity,
        score: Float,
        isExact: Boolean
    ) {
        val prev = map[card.cardId]
        if (prev == null || score > prev.score) {
            map[card.cardId] = ScoredCardMatch(card = card, score = score, isExactMatch = isExact)
        }
    }

    private fun fixMixedAlphaNumericToken(raw: String): String {
        if (raw.all { it.isDigit() || it in setOf('O', 'I', 'L', '|', 'S', 'B', 'D', 'Z', 'Q', 'G', '\'') } &&
            !raw.startsWith("SL")
        ) {
            return fixOcrDigits(raw)
        }
        val m = MIXED_ALPHA_NUMERIC_REGEX.matchEntire(raw)
        return if (m != null) {
            m.groupValues[1] + fixOcrDigits(m.groupValues[2]) + m.groupValues[3].lowercase()
        } else {
            fixOcrDigits(raw)
        }
    }

    internal fun normalizeSetCode(raw: String): String {
        return raw.trim().lowercase().replace("-", "").replace("_", "").replace(" ", "")
    }

    internal fun fixOcrDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            when (ch) {
                'O', 'o', 'Q', 'D' -> sb.append('0')
                'I', 'l', '|', '\'' -> sb.append('1')
                'S' -> sb.append('5')
                'B' -> sb.append('8')
                'Z' -> sb.append('2')
                'G' -> sb.append('6')
                else -> sb.append(ch.uppercaseChar())
            }
        }
        return sb.toString()
    }

    internal fun normalizeNumberToken(raw: String): String {
        return raw.trim().lowercase().replace(" ", "")
    }

    internal fun normalizeCompactCode(token: String): String {
        val clean = token.replace("-", "").replace(" ", "")
        val m = ALPHA_PREFIX_DIGITS_REGEX.matchEntire(clean)
        return if (m != null) "${m.groupValues[1]}${m.groupValues[2]}" else clean
    }

    internal fun canonicalizeLocal(token: String): String {
        val clean = normalizeCompactCode(token)
        if (clean.isEmpty()) return ""
        if (clean.length >= 2 && (clean.last() == 'a' || clean.last() == 'b') && clean.dropLast(1).all { it.isDigit() }) {
            val num = clean.dropLast(1).trimStart('0').ifEmpty { "0" }
            return "$num${clean.last()}"
        }
        return if (clean.all { it.isDigit() }) {
            clean.trimStart('0').ifEmpty { "0" }
        } else {
            clean
        }
    }

    internal fun canonicalizeSlash(normSlash: String): String {
        val left = canonicalizeLocal(normSlash.substringBefore('/'))
        val rightRaw = normSlash.substringAfter('/').trim()
        val right = if (rightRaw.all { it.isDigit() }) {
            rightRaw.trimStart('0').ifEmpty { "0" }
        } else {
            rightRaw
        }
        return "$left/$right"
    }

    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
