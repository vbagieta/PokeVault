package com.example.scanner

import java.text.Normalizer

enum class OcrTitleScript {
    NONE,
    LATIN,
    JAPANESE
}

enum class OcrRoiZone {
    NONE,
    OUTSIDE,
    TITLE,
    NUMBER_LEFT,
    NUMBER_RIGHT,
    OTHER_INSIDE
}

data class OcrObservedLine(
    val text: String,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val left: Float = cx,
    val top: Float = cy,
    val right: Float = cx,
    val bottom: Float = cy,
    val hasSpatialInfo: Boolean = false,
    val insideFrameFraction: Float = 1f,
    val roiZone: OcrRoiZone = OcrRoiZone.NONE
)

data class ParsedOcrFrame(
    val fullNumber: String? = null,
    val localNumber: String? = null,
    val setCodeHint: String? = null,
    val expectedSetCount: Int? = null,
    val normalizedFullNumber: String? = null,
    val normalizedLocalNumber: String? = null,
    val rawSetDenominator: String? = null,
    val nameCandidates: List<String> = emptyList(),
    val detectedTitleScript: OcrTitleScript = OcrTitleScript.NONE,
    val hasTitleZoneText: Boolean = false,
    val hasNumberZoneDetection: Boolean = false,
    val isLikelyBasicEnergyOcr: Boolean = false
)

class OcrStabilizer(
    private val requiredConsistentFrames: Int = 2,
    private val windowMillis: Long = 1800L,
    private val maxWindowSize: Int = 6
) {
    private data class ReadingRecord(
        val key: String,
        val frame: ParsedOcrFrame,
        val timestamp: Long
    )

    private val history = ArrayDeque<ReadingRecord>()
    private var lastDispatchedKey: String? = null
    private var lastDispatchedAt: Long = 0L
    private var consecutiveNoCodeFrames: Int = 0

    fun submit(frame: ParsedOcrFrame, nowMillis: Long = System.currentTimeMillis()): OcrStableResult? {
        val key = buildKey(frame) ?: run {
            pruneOld(nowMillis)
            consecutiveNoCodeFrames++
            return null
        }

        consecutiveNoCodeFrames = 0
        pruneOld(nowMillis)
        history.addLast(ReadingRecord(key, frame, nowMillis))
        while (history.size > maxWindowSize) {
            history.removeFirst()
        }

        val matchingRecords = history.filter { it.key == key }
        val matchingCount = matchingRecords.size
        if (matchingCount >= requiredConsistentFrames) {
            val cooldownPassed = nowMillis - lastDispatchedAt > 2500L
            if (key != lastDispatchedKey || cooldownPassed) {
                lastDispatchedKey = key
                lastDispatchedAt = nowMillis
                val bestFrame = mergeMatchingFrames(matchingRecords.map { it.frame })
                return OcrStableResult(frame = bestFrame, matchedFrames = matchingCount)
            }
        }
        return null
    }

    /**
     * Records a frame with no recognized card code. Returns true once the card appears
     * to have been removed from the frame (>= 2 consecutive empty frames).
     */
    fun onNoCodeDetected(nowMillis: Long = System.currentTimeMillis()): Boolean {
        pruneOld(nowMillis)
        consecutiveNoCodeFrames++
        if (consecutiveNoCodeFrames >= 2) {
            lastDispatchedKey = null
            history.clear()
            return true
        }
        return false
    }

    fun reset() {
        history.clear()
        lastDispatchedKey = null
        lastDispatchedAt = 0L
        consecutiveNoCodeFrames = 0
    }

    private fun pruneOld(nowMillis: Long) {
        while (history.isNotEmpty() && nowMillis - history.first().timestamp > windowMillis) {
            history.removeFirst()
        }
    }

    private fun buildKey(frame: ParsedOcrFrame): String? {
        val code = (frame.normalizedFullNumber ?: frame.normalizedLocalNumber
            ?: frame.fullNumber ?: frame.localNumber)?.trim()?.uppercase()
        if (code.isNullOrBlank()) return null
        return code
    }

    private fun mergeMatchingFrames(frames: List<ParsedOcrFrame>): ParsedOcrFrame {
        val latest = frames.last()
        val bestFull = frames.firstNotNullOfOrNull { it.fullNumber }
        val bestLocal = frames.firstNotNullOfOrNull { it.localNumber }
        val bestSetHint = frames.lastNotNullOfOrNull { it.setCodeHint }
        val bestSetCount = frames.lastNotNullOfOrNull { it.expectedSetCount }
        val bestDenominator = frames.lastNotNullOfOrNull { it.rawSetDenominator }
        val mergedNames = frames.flatMap { it.nameCandidates }.distinct().take(4)
        val mergedScript = frames.map { it.detectedTitleScript }.firstOrNull { it == OcrTitleScript.JAPANESE }
            ?: frames.map { it.detectedTitleScript }.firstOrNull { it != OcrTitleScript.NONE }
            ?: CardOcrParser.classifyListScript(mergedNames)
        val hasTitle = frames.any { it.hasTitleZoneText } || mergedNames.isNotEmpty()
        val hasNumber = frames.any { it.hasNumberZoneDetection } || bestFull != null || bestLocal != null
        val basicEnergyFlag = frames.any { it.isLikelyBasicEnergyOcr }
        return latest.copy(
            fullNumber = bestFull ?: latest.fullNumber,
            localNumber = bestLocal ?: latest.localNumber,
            setCodeHint = bestSetHint,
            expectedSetCount = bestSetCount,
            rawSetDenominator = bestDenominator,
            nameCandidates = mergedNames,
            detectedTitleScript = mergedScript,
            hasTitleZoneText = hasTitle,
            hasNumberZoneDetection = hasNumber,
            isLikelyBasicEnergyOcr = basicEnergyFlag
        )
    }

    private inline fun <T, R : Any> List<T>.lastNotNullOfOrNull(transform: (T) -> R?): R? {
        for (i in indices.reversed()) {
            val res = transform(this[i])
            if (res != null) return res
        }
        return null
    }
}

data class OcrStableResult(
    val frame: ParsedOcrFrame,
    val matchedFrames: Int
)

object CardOcrParser {
    // Normalized ROI regions inside the 2.5:3.5 card frame [0.0..1.0]
    const val TITLE_X_MIN = 0.04f
    const val TITLE_X_MAX = 0.74f
    const val TITLE_Y_MIN = 0.02f
    const val TITLE_Y_MAX = 0.17f

    const val NUMBER_Y_MIN = 0.85f
    const val NUMBER_Y_MAX = 0.99f
    const val NUMBER_LEFT_X_MIN = 0.02f
    const val NUMBER_LEFT_X_MAX = 0.55f
    const val NUMBER_RIGHT_X_MIN = 0.45f
    const val NUMBER_RIGHT_X_MAX = 0.98f

    // Matches Japanese/Chinese promo numbers: 045/SV-P, 123/S-P, 365/SM-P, 010/XY-P
    private val jaPromoSlashRegex = Regex(
        """(?:^|[^A-Za-z0-9/])(\d{1,4})\s*[/|\\]\s*((?:SV|S|SM|XY|BW|DPT|DP|L|ADV|PCG|M)-P)(?![A-Za-z0-9/])""",
        RegexOption.IGNORE_CASE
    )

    // Matches standard & subset card numbers: 111/111, 011/182, SV001/SV198, TG01/TG30, GG01/GG70, RC01/RC32, SH01/SH11, SL01/SL12, H1/H32
    private val slashNumberRegex = Regex(
        """(?:^|[^A-Za-z0-9/])([A-Za-z]{0,4}\d{1,4}[A-Za-z]?)\s*[/|\\]\s*([A-Za-z]{0,4}\d{1,4})(?![A-Za-z0-9/])"""
    )

    // Matches Black Star & special promo codes: SWSH284, SWSH 284, SVP 045, SVP EN 085, MEP 001, SM210, XY177, BW101, PROMO 012
    private val promoNumberRegex = Regex(
        """\b(SWSH|SVP|MEP|SMP|SM|XYP|XY|BWP|BW|HGSS|DP|POP|PROMO)\s*[-#:]?\s*(?:EN\s*)?(\d{1,4})\b""",
        RegexOption.IGNORE_CASE
    )

    // Matches modern set code tag followed by number without slash: "SVP EN 045" / "MEW EN 025"
    private val setTagWithNumberRegex = Regex(
        """\b([A-Z0-9]{3,4})\s+EN\s+(\d{1,4})\b""",
        RegexOption.IGNORE_CASE
    )

    // Matches Japanese/Chinese set code followed by number without slash: "SV2a 025", "SV8a 187", "SV-P 001"
    private val jaSetWithNumberRegex = Regex(
        """\b((?:SV|S|SM|XY|BW|DP)(?:\d{1,2}[A-Z]?|-P))\s+(\d{1,4})\b""",
        RegexOption.IGNORE_CASE
    )

    // Matches generic XXXX111 code formats in card footer (e.g. GG35, TG01, SV001, RC12, SH05, SL03, PR284)
    private val genericAlphanumericCodeRegex = Regex(
        """\b([A-Za-z]{2,5})\s*[-#:]?\s*(\d{2,4})\b"""
    )

    // Matches standalone bottom card number (1..3 digits, excluding 4-digit years)
    private val standaloneBottomNumberRegex = Regex(
        """(?<![A-Za-z0-9/.-])0*(\d{1,3})(?![A-Za-z0-9/.-])"""
    )

    // Matches modern SV/Mega set code tag printed next to or just above the number (e.g. "MEW EN", "SVI EN", "30TH EN")
    private val setCodeTagRegex = Regex(
        """\b([A-Z0-9]{3,4})\s+EN\b"""
    )

    // Matches Japanese footer set codes (e.g. "SV2a", "SV8a", "S12a", "SM12a", "SV-P", "S-P")
    private val jaSetCodeRegex = Regex(
        """\b((?:SV|S|SM|XY|BW|DP)(?:\d{1,2}[A-Z]?|-P))\b""",
        RegexOption.IGNORE_CASE
    )

    private val promoStandaloneSetPrefixes = setOf("SWSH", "SM", "XY", "BW", "DP", "HGSS", "POP")

    private val noiseCodePrefixes = setOf(
        "HP", "LV", "NO", "STAGE", "EX", "GX", "VMAX", "VSTAR", "CARD", "TURN",
        "ILLUS", "DMG", "WEAK", "RES", "RET", "PLUS", "MINUS", "MAX", "MIN",
        "SET", "EN", "JP", "THE", "AND", "FOR", "ALL", "ANY", "USE", "PUT",
        "ADD", "YOU", "ITS", "FROM", "WITH", "THIS", "THAT", "EACH", "YOUR",
        "SAR", "CSR", "CHR", "RRR", "UR", "SR", "RR", "AR"
    )

    private val basicEnergyLineRegex = Regex(
        """^(?:basic\s+)?(grass|fire|water|lightning|electric|psychic|fighting|darkness|dark|metal|steel|fairy)\s+energy$""",
        RegexOption.IGNORE_CASE
    )

    private val cjkBasicEnergyLineRegex = Regex(
        """^基本.+(?:エネルギー|能量)$"""
    )

    private val jaPromoDenomRegex = Regex("""^([A-Z]{1,4})\s*-\s*P$""")
    private val codeSeparatorRegex = Regex("""[\s\-]+""")
    private val codeLeadingZeroPartsRegex = Regex("""^([A-Z]*)0*(\d+)([A-Z]*)$""")
    private val pureNumericThreeDigitsRegex = Regex("""^\d{1,3}$""")
    private val standaloneLeadingZeroTokenRegex = Regex("""(?<![A-Za-z0-9/.-])(0*\d{1,3})(?![A-Za-z0-9/.-])""")
    private val hpPrefixRegex = Regex("""\bHP\s*\d+\b""", RegexOption.IGNORE_CASE)
    private val hpSuffixRegex = Regex("""\b\d+\s*HP\b""", RegexOption.IGNORE_CASE)
    private val stagePrefixRegex = Regex("""^(?:Basic|Stage\s*[12]|Restored)\s+""", RegexOption.IGNORE_CASE)
    private val trainerPrefixRegex = Regex("""^(?:Trainer|Item|Supporter|Stadium|Pok[eé]mon\s*Tool|Ace\s*Spec)\s*[-–:]?\s*""", RegexOption.IGNORE_CASE)
    private val stageSuffixRegex = Regex("""\s+(?:Basic|Stage\s*[12])$""", RegexOption.IGNORE_CASE)
    private val cjkStagePrefixRegex = Regex("""^(?:たね|1進化|2進化|基礎|基础|1階進化|1阶进化|2階進化|2阶进化)\s+""")
    private val whitespaceCollapseRegex = Regex("""\s+""")
    private val trailingAttackDamageRegex = Regex("""\s+(\d{2,3})[+×x-]?$""")
    private val copyrightYearRegex = Regex("""\b(?:199\d|20[0-3]\d)\b""")

    private val ignoredNameLineKeywords = listOf(
        "illus", "©", "nintendo", "creatures", "game freak", "weakness", "resistance",
        "retreat", "evolves from", "put this card", "during your turn", "flip a coin",
        "search your deck", "shuffle your deck", "discard ", "draw ", "damage", "attach ",
        "poké-power", "poke-power", "poké-body", "poke-body", "vstar power",
        "basic energy", "rule box", "you may play", "weaknesses", "illustrator",
        "自分の番", "山札", "トラッシュ", "ダメージ", "にげる", "弱点", "抵抗力",
        "從牌庫", "从牌库", "棄牌區", "弃牌区", "傷害", "伤害", "撤退", "弱點", "弱点"
    )

    private val standaloneHeaderWords = setOf(
        "basic", "stage 1", "stage 2", "trainer", "item", "supporter", "stadium",
        "pokémon tool", "pokemon tool", "ace spec", "special energy", "basic energy",
        "energy", "ability", "hp", "trainer's", "mega", "restored", "tera",
        "たね", "1進化", "2進化", "トレーナーズ", "グッズ", "サポート", "スタジアム",
        "ポケモンのどうぐ", "特殊エネルギー", "基本エネルギー", "特性", "ワザ",
        "基礎", "基础", "1階進化", "1阶进化", "2階進化", "2阶进化", "訓練家卡", "训练家卡",
        "物品", "支援者", "競技場", "竞技场", "寶可夢道具", "宝可梦道具", "特殊能量", "基本能量"
    )

    fun classifyRoiZone(
        cx: Float,
        cy: Float,
        insideFrameFraction: Float = 1f
    ): OcrRoiZone {
        if (cx !in 0f..1f || cy !in 0f..1f || insideFrameFraction <= 0.50f) {
            return OcrRoiZone.OUTSIDE
        }
        if (cy in TITLE_Y_MIN..TITLE_Y_MAX && cx in TITLE_X_MIN..TITLE_X_MAX) {
            return OcrRoiZone.TITLE
        }
        if (cy in NUMBER_Y_MIN..NUMBER_Y_MAX) {
            if (cx in NUMBER_LEFT_X_MIN..NUMBER_LEFT_X_MAX) return OcrRoiZone.NUMBER_LEFT
            if (cx in NUMBER_RIGHT_X_MIN..NUMBER_RIGHT_X_MAX) return OcrRoiZone.NUMBER_RIGHT
        }
        return OcrRoiZone.OTHER_INSIDE
    }

    fun resolveEffectiveZone(line: OcrObservedLine): OcrRoiZone {
        if (!line.hasSpatialInfo) return OcrRoiZone.NONE
        if (line.roiZone != OcrRoiZone.NONE) return line.roiZone
        return classifyRoiZone(
            cx = line.cx,
            cy = line.cy,
            insideFrameFraction = line.insideFrameFraction
        )
    }

    fun isCjkOrKanaChar(ch: Char): Boolean {
        return ch in '\u3040'..'\u309F' || // Hiragana
            ch in '\u30A0'..'\u30FF' || // Katakana
            ch in '\uFF65'..'\uFF9F' || // Halfwidth Katakana
            ch in '\u4E00'..'\u9FFF' || // CJK Unified Ideographs
            ch in '\u3400'..'\u4DBF'    // CJK Extension A
    }

    fun classifyTextScript(text: String): OcrTitleScript {
        var hasKana = false
        var hanCount = 0
        var latinCount = 0
        for (ch in text) {
            when {
                ch in '\u3040'..'\u309F' || ch in '\u30A0'..'\u30FF' || ch in '\uFF65'..'\uFF9F' -> {
                    hasKana = true
                }
                ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF' -> {
                    hanCount++
                }
                (ch in 'A'..'Z') || (ch in 'a'..'z') -> {
                    latinCount++
                }
            }
        }
        return when {
            hasKana -> OcrTitleScript.JAPANESE
            hanCount > 0 && hanCount >= latinCount -> OcrTitleScript.JAPANESE
            latinCount > 0 -> OcrTitleScript.LATIN
            else -> OcrTitleScript.NONE
        }
    }

    fun classifyListScript(candidates: List<String>): OcrTitleScript {
        if (candidates.isEmpty()) return OcrTitleScript.NONE
        val scripts = candidates.map { classifyTextScript(it) }
        return when {
            OcrTitleScript.JAPANESE in scripts -> OcrTitleScript.JAPANESE
            OcrTitleScript.LATIN in scripts -> OcrTitleScript.LATIN
            else -> OcrTitleScript.NONE
        }
    }

    fun normalizeCardCode(raw: String): String {
        val trimmed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFKC).uppercase()
        if (trimmed.isEmpty()) return ""
        if (trimmed.contains("/")) {
            val parts = trimmed.split("/", limit = 2)
            val left = normalizeSingleCodePart(parts[0])
            val right = normalizeSingleCodePart(parts[1])
            return "$left/$right"
        }
        return normalizeSingleCodePart(trimmed)
    }

    private fun normalizeSingleCodePart(part: String): String {
        val trimmedUpper = part.trim().uppercase()
        val jaPromoDenom = jaPromoDenomRegex.find(trimmedUpper)
        if (jaPromoDenom != null) {
            return "${jaPromoDenom.groupValues[1]}-P"
        }
        val compact = trimmedUpper.replace(codeSeparatorRegex, "")
        val match = codeLeadingZeroPartsRegex.find(compact)
        return if (match != null) {
            val prefix = match.groupValues[1]
            val digits = match.groupValues[2].trimStart('0').ifEmpty { "0" }
            val suffix = match.groupValues[3]
            "$prefix$digits$suffix"
        } else {
            compact
        }
    }

    fun parse(rawText: String): ParsedOcrFrame {
        if (rawText.isBlank()) return ParsedOcrFrame()
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return parseLines(lines)
    }

    /**
     * Expects lines ordered with highest priority first (e.g. bottom-left corner lines first).
     */
    fun parseLines(orderedLines: List<String>): ParsedOcrFrame {
        if (orderedLines.isEmpty()) return ParsedOcrFrame()
        val observed = orderedLines
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { OcrObservedLine(text = it, cx = 0.5f, cy = 0.5f, hasSpatialInfo = false) }
        return parseObservedLines(observed)
    }

    fun parseObservedLines(observedLines: List<OcrObservedLine>): ParsedOcrFrame {
        if (observedLines.isEmpty()) return ParsedOcrFrame()

        val cleanedWithZones = observedLines
            .mapNotNull { line ->
                val trimmed = Normalizer.normalize(line.text.trim(), Normalizer.Form.NFKC)
                    .replace('／', '/')
                    .replace('｜', '|')
                if (trimmed.isEmpty()) return@mapNotNull null
                val effectiveZone = resolveEffectiveZone(line)
                if (effectiveZone == OcrRoiZone.OUTSIDE) return@mapNotNull null
                line.copy(text = trimmed, roiZone = effectiveZone)
            }
        if (cleanedWithZones.isEmpty()) return ParsedOcrFrame()

        val hasSpatial = cleanedWithZones.any { it.hasSpatialInfo }

        val nameCandidates = extractNameCandidates(cleanedWithZones, hasSpatial)
        val detectedScript = classifyListScript(nameCandidates)
        val hasTitleText = nameCandidates.isNotEmpty()
        val isBasicEnergyText = detectLikelyBasicEnergy(cleanedWithZones, hasSpatial)

        // Strict ROI scoping: when spatial info exists, ONLY lines inside the bottom Number Zone
        // (Y: 0.85..0.99, left or right corner) may be parsed as card numbers.
        val numberZoneLines = if (hasSpatial) {
            cleanedWithZones
                .filter {
                    it.roiZone == OcrRoiZone.NUMBER_LEFT || it.roiZone == OcrRoiZone.NUMBER_RIGHT
                }
                .sortedWith(
                    compareBy<OcrObservedLine> { line ->
                        when (line.roiZone) {
                            OcrRoiZone.NUMBER_LEFT -> 0
                            OcrRoiZone.NUMBER_RIGHT -> 1
                            else -> 2
                        }
                    }.thenByDescending { it.cy }.thenBy { it.cx }
                )
        } else {
            cleanedWithZones
        }

        val rawTexts = numberZoneLines.map { it.text }
        val candidates = buildList {
            numberZoneLines.forEachIndexed { idx, line ->
                add(Triple(line.text, idx, line.roiZone))
                if (idx + 1 < numberZoneLines.size) {
                    val next = numberZoneLines[idx + 1]
                    val sameCorner = !hasSpatial ||
                        (line.roiZone == next.roiZone &&
                            kotlin.math.abs(line.cy - next.cy) <= 0.14f &&
                            kotlin.math.abs(line.cx - next.cx) <= 0.38f)
                    if (sameCorner) {
                        add(Triple("${line.text} ${next.text}", idx, line.roiZone))
                    }
                }
            }
        }

        // 0. Japanese/Chinese promo slash formats: 045/SV-P, 123/S-P, 365/SM-P, 010/XY-P
        for ((line, _, _) in candidates) {
            val jaPromo = jaPromoSlashRegex.find(line)
            if (jaPromo != null) {
                val left = jaPromo.groupValues[1].uppercase()
                val right = jaPromo.groupValues[2].uppercase()
                val full = "$left/$right"
                return ParsedOcrFrame(
                    fullNumber = full,
                    localNumber = left,
                    setCodeHint = right,
                    expectedSetCount = null,
                    normalizedFullNumber = normalizeCardCode(full),
                    normalizedLocalNumber = normalizeCardCode(left),
                    rawSetDenominator = right,
                    nameCandidates = nameCandidates,
                    detectedTitleScript = detectedScript,
                    hasTitleZoneText = hasTitleText,
                    hasNumberZoneDetection = true,
                    isLikelyBasicEnergyOcr = isBasicEnergyText
                )
            }
        }

        // 1. Slash formats: 111/111, 011/182, SV001/SV198, TG01/TG30, GG01/GG70, RC01/RC32, SH01/SH11, SL01/SL12
        for ((line, idx, zone) in candidates) {
            val slash = slashNumberRegex.find(line)
            if (slash != null) {
                val left = slash.groupValues[1].uppercase()
                val right = slash.groupValues[2].uppercase()
                val inStrictNumberZone = zone == OcrRoiZone.NUMBER_LEFT || zone == OcrRoiZone.NUMBER_RIGHT
                if (isPlausibleCardFraction(left, right, inStrictNumberZone)) {
                    val expectedCount = if (right.all { it.isDigit() }) right.toIntOrNull() else null
                    val setHint = findNearbySetCode(line, rawTexts.getOrNull(idx - 1), rawTexts.getOrNull(idx + 1))
                    val full = "$left/$right"
                    return ParsedOcrFrame(
                        fullNumber = full,
                        localNumber = left,
                        setCodeHint = setHint,
                        expectedSetCount = expectedCount,
                        normalizedFullNumber = normalizeCardCode(full),
                        normalizedLocalNumber = normalizeCardCode(left),
                        rawSetDenominator = right,
                        nameCandidates = nameCandidates,
                        detectedTitleScript = detectedScript,
                        hasTitleZoneText = hasTitleText,
                        hasNumberZoneDetection = true,
                        isLikelyBasicEnergyOcr = isBasicEnergyText
                    )
                }
            }
        }

        // 2. Known Black Star & special promo formats: SWSH284, SVP 045, SVP EN 085, MEP 001, PROMO 012
        for ((line, _, _) in candidates) {
            val promo = promoNumberRegex.find(line)
            if (promo != null) {
                val prefix = promo.groupValues[1].uppercase()
                val digits = promo.groupValues[2]
                val combined = "$prefix$digits"
                val local = if (prefix in promoStandaloneSetPrefixes) combined else digits
                return ParsedOcrFrame(
                    fullNumber = combined,
                    localNumber = local,
                    setCodeHint = prefix,
                    expectedSetCount = null,
                    normalizedFullNumber = normalizeCardCode(combined),
                    normalizedLocalNumber = normalizeCardCode(local),
                    rawSetDenominator = null,
                    nameCandidates = nameCandidates,
                    detectedTitleScript = detectedScript,
                    hasTitleZoneText = hasTitleText,
                    hasNumberZoneDetection = true,
                    isLikelyBasicEnergyOcr = isBasicEnergyText
                )
            }
        }

        // 3a. Modern "<SET> EN <NUM>" without slash
        for ((line, _, _) in candidates) {
            val setAndNum = setTagWithNumberRegex.find(line)
            if (setAndNum != null) {
                val setTag = setAndNum.groupValues[1].uppercase()
                val num = setAndNum.groupValues[2]
                if (setTag !in noiseCodePrefixes) {
                    return ParsedOcrFrame(
                        fullNumber = null,
                        localNumber = num,
                        setCodeHint = setTag,
                        expectedSetCount = null,
                        normalizedFullNumber = null,
                        normalizedLocalNumber = normalizeCardCode(num),
                        rawSetDenominator = null,
                        nameCandidates = nameCandidates,
                        detectedTitleScript = detectedScript,
                        hasTitleZoneText = hasTitleText,
                        hasNumberZoneDetection = true,
                        isLikelyBasicEnergyOcr = isBasicEnergyText
                    )
                }
            }
        }

        // 3b. Japanese/Chinese "<SET_CODE> <NUM>" without slash (e.g. "SV2a 025", "SV-P 001")
        for ((line, _, _) in candidates) {
            val jaSetAndNum = jaSetWithNumberRegex.find(line)
            if (jaSetAndNum != null) {
                val setTag = jaSetAndNum.groupValues[1].uppercase()
                val num = jaSetAndNum.groupValues[2]
                return ParsedOcrFrame(
                    fullNumber = null,
                    localNumber = num,
                    setCodeHint = setTag,
                    expectedSetCount = null,
                    normalizedFullNumber = null,
                    normalizedLocalNumber = normalizeCardCode(num),
                    rawSetDenominator = null,
                    nameCandidates = nameCandidates,
                    detectedTitleScript = detectedScript,
                    hasTitleZoneText = hasTitleText,
                    hasNumberZoneDetection = true,
                    isLikelyBasicEnergyOcr = isBasicEnergyText
                )
            }
        }

        // 4. Generic XXXX111 alphanumeric footer code (e.g. GG35, TG01, SV001, RC12, SH05, SL03, PR284)
        for ((line, idx, _) in candidates) {
            val generic = genericAlphanumericCodeRegex.find(line)
            if (generic != null) {
                val prefix = generic.groupValues[1].uppercase()
                val digits = generic.groupValues[2]
                if (prefix !in noiseCodePrefixes && digits.length in 2..4) {
                    val combined = "$prefix$digits"
                    val setHint = findNearbySetCode(line, rawTexts.getOrNull(idx - 1), rawTexts.getOrNull(idx + 1))
                    return ParsedOcrFrame(
                        fullNumber = combined,
                        localNumber = combined,
                        setCodeHint = setHint,
                        expectedSetCount = null,
                        normalizedFullNumber = normalizeCardCode(combined),
                        normalizedLocalNumber = normalizeCardCode(combined),
                        rawSetDenominator = null,
                        nameCandidates = nameCandidates,
                        detectedTitleScript = detectedScript,
                        hasTitleZoneText = hasTitleText,
                        hasNumberZoneDetection = true,
                        isLikelyBasicEnergyOcr = isBasicEnergyText
                    )
                }
            }
        }

        // 5. Pure standalone footer numbers (e.g. "004", "12", "111" in vintage/promo footers)
        // Restricted strictly to Number Zone when spatial info is present, or isolated numeric lines without spatial info.
        for ((line, idx, zone) in candidates) {
            val inStrictNumberZone = zone == OcrRoiZone.NUMBER_LEFT || zone == OcrRoiZone.NUMBER_RIGHT
            val isPureNumericLine = pureNumericThreeDigitsRegex.matches(line.trim())
            if (!inStrictNumberZone && !isPureNumericLine) continue
            if (isCopyrightLine(line)) continue

            val standalone = standaloneBottomNumberRegex.find(line) ?: continue
            val rawDigits = standalone.groupValues[1]
            val numericValue = rawDigits.toIntOrNull() ?: continue
            if (numericValue !in 1..999) continue
            // Preserve leading zeros if present in raw matched substring
            val fullTokenMatch = standaloneLeadingZeroTokenRegex.find(line)
            val rawToken = fullTokenMatch?.groupValues?.get(1) ?: rawDigits
            val setHint = findNearbySetCode(line, rawTexts.getOrNull(idx - 1), rawTexts.getOrNull(idx + 1))
            return ParsedOcrFrame(
                fullNumber = null,
                localNumber = rawToken,
                setCodeHint = setHint,
                expectedSetCount = null,
                normalizedFullNumber = null,
                normalizedLocalNumber = normalizeCardCode(rawToken),
                rawSetDenominator = null,
                nameCandidates = nameCandidates,
                detectedTitleScript = detectedScript,
                hasTitleZoneText = hasTitleText,
                hasNumberZoneDetection = true,
                isLikelyBasicEnergyOcr = isBasicEnergyText
            )
        }

        return ParsedOcrFrame(
            nameCandidates = nameCandidates,
            detectedTitleScript = detectedScript,
            hasTitleZoneText = hasTitleText,
            hasNumberZoneDetection = false,
            isLikelyBasicEnergyOcr = isBasicEnergyText
        )
    }

    private fun extractNameCandidates(
        lines: List<OcrObservedLine>,
        hasSpatial: Boolean
    ): List<String> {
        val titleZoneLines = if (hasSpatial) {
            lines.filter { it.roiZone == OcrRoiZone.TITLE }
                .sortedWith(compareBy<OcrObservedLine> { it.cy }.thenBy { it.cx })
        } else {
            lines
        }

        val results = LinkedHashSet<String>()
        for (line in titleZoneLines) {
            val cleaned = cleanPossibleNameLine(line.text) ?: continue
            results.add(cleaned)
            if (results.size >= 4) break
        }
        return results.toList()
    }

    private fun cleanPossibleNameLine(raw: String): String? {
        val trimmed = raw.trim()
        val hasCjk = trimmed.any { isCjkOrKanaChar(it) }
        val minInputLen = if (hasCjk) 2 else 3
        if (trimmed.length < minInputLen || trimmed.length > 48) return null
        val lower = trimmed.lowercase()

        if (ignoredNameLineKeywords.any { lower.contains(it) }) return null
        if (jaPromoSlashRegex.containsMatchIn(trimmed)) return null
        if (slashNumberRegex.containsMatchIn(trimmed)) return null
        if (promoNumberRegex.containsMatchIn(trimmed)) return null
        if (setCodeTagRegex.containsMatchIn(trimmed.uppercase())) return null

        var candidate = trimmed
            .replace(hpPrefixRegex, " ")
            .replace(hpSuffixRegex, " ")
            .replace(stagePrefixRegex, "")
            .replace(trainerPrefixRegex, "")
            .replace(stageSuffixRegex, "")
            .replace(cjkStagePrefixRegex, "")
            .replace(whitespaceCollapseRegex, " ")
            .trim()
            .trim('-', ':', '.', '•', '|', '・')

        val candHasCjk = candidate.any { isCjkOrKanaChar(it) }
        val minCandLen = if (candHasCjk) 2 else 3
        if (candidate.length < minCandLen) return null
        val candLower = candidate.lowercase()
        if (candLower in standaloneHeaderWords) return null
        if (basicEnergyLineRegex.matches(candidate)) return null
        if (cjkBasicEnergyLineRegex.matches(candidate.replace(" ", ""))) return null
        if (candidate.all { !it.isLetter() }) return null
        // Ignore pure attack cost/damage lines like "Flamethrower 120" when numeric tail dominates
        val trailingMatch = trailingAttackDamageRegex.find(candidate)
        if (trailingMatch != null) {
            val trailingNum = trailingMatch.groupValues[1].toIntOrNull()
            if (trailingNum != null && trailingNum >= 10) {
                return null
            }
        }
        return candidate
    }

    private fun detectLikelyBasicEnergy(
        lines: List<OcrObservedLine>,
        hasSpatial: Boolean
    ): Boolean {
        val targetLines = if (hasSpatial) {
            lines.filter { it.roiZone != OcrRoiZone.OUTSIDE }
        } else {
            lines
        }
        return targetLines.any { line ->
            val cleaned = line.text.trim().replace(whitespaceCollapseRegex, " ")
            basicEnergyLineRegex.matches(cleaned) ||
                cjkBasicEnergyLineRegex.matches(cleaned.replace(" ", ""))
        }
    }

    private fun isCopyrightLine(line: String): Boolean {
        val lower = line.lowercase()
        return lower.contains("©") ||
            lower.contains("nintendo") ||
            lower.contains("creatures") ||
            lower.contains("game freak") ||
            lower.contains("pokémon") ||
            lower.contains("pokemon") ||
            lower.contains("wizards") ||
            copyrightYearRegex.containsMatchIn(line)
    }

    private fun isPlausibleCardFraction(
        left: String,
        right: String,
        strictlyInNumberZone: Boolean
    ): Boolean {
        val rightDigits = right.filter { it.isDigit() }.toIntOrNull() ?: return false
        val leftDigits = left.filter { it.isDigit() }.toIntOrNull() ?: return false
        if (leftDigits <= 0 && left.none { it.isLetter() }) return false
        val minRight = if (strictlyInNumberZone) 3 else 8
        if (right.all { it.isDigit() } && rightDigits < minRight) return false
        if (leftDigits > 9999 || rightDigits > 9999) return false
        return true
    }

    private fun findNearbySetCode(currentLine: String, prevLine: String?, nextLine: String?): String? {
        val texts = listOfNotNull(currentLine, prevLine, nextLine)
        for (t in texts) {
            val match = setCodeTagRegex.find(t.uppercase()) ?: continue
            val code = match.groupValues[1]
            if (code !in setOf("THE", "AND", "FOR", "HP", "NOT")) {
                return code
            }
        }
        for (t in texts) {
            val match = jaSetCodeRegex.find(t.uppercase()) ?: continue
            return match.groupValues[1].uppercase()
        }
        return null
    }
}
