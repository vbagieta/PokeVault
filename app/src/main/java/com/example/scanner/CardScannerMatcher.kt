package com.example.scanner

import com.example.data.local.CardCatalogEntity
import com.example.data.local.CardVisualHashEntity
import kotlin.math.max
import kotlin.math.min

data class ScoredCardMatch(
    val card: CardCatalogEntity,
    val score: Float,
    val confidencePercent: Int,
    val numberScore: Float,
    val nameScore: Float,
    val visualScore: Float,
    val bestHamming: Int?
)

data class ScanMatchResult(
    val topMatches: List<ScoredCardMatch>,
    val isConfidentSingleMatch: Boolean,
    val detectedNumber: String?,
    val detectedName: String?
)

object CardScannerMatcher {

    // Matches collector numbers: 001/132, 214/S-P, TG16/TG30, GG05/GG70, 4/102, SV01/SV122
    private val SLASH_NUMBER_REGEX = Regex("""([A-Za-z]{0,4}[0-9OIl|SBDZQ]{1,4})\s*[/\\]\s*([A-Za-z0-9OIl|SBDZQ\-]{1,6})""")
    // Matches promo numbers without slash (even with star/symbol/newline between prefix and digits):
    // SWSH203, SWSH 203, SVP 001, SVP ★ 049, MEP 012, SM123, XY49, BW100, HGSS18, DP49
    private val PROMO_NUMBER_REGEX = Regex(
        """\b(SWSH|SVP|MEP|SM|XY|BW|HGSS|DP|NP|WP|PR|PROMO)[\s\-\#\.\*★☆•·]{0,4}([0-9OIl|SBDZQ]{1,4})\b""",
        RegexOption.IGNORE_CASE
    )
    // Matches trailing promo label: "049 PROMO" or "49 PROMO"
    private val TRAILING_PROMO_REGEX = Regex("""\b([0-9OIl|]{1,3})[\s★☆•·]{0,3}PROMO\b""", RegexOption.IGNORE_CASE)
    // Matches zero-padded 3-digit collector/promo numbers (e.g. "049", "001") anywhere in bottom strip
    private val ZERO_PADDED_NUMBER_REGEX = Regex("""(?<![A-Za-z0-9/\\-])(0[0-9OIl]{2})(?![A-Za-z0-9/\\-])""")
    // Matches standalone 2-3 digit promo numbers in the bottom strip (e.g. "049", "49"), excluding copyright years
    private val STANDALONE_NUMBER_REGEX = Regex("""(?<![A-Za-z0-9/\\-])([0-9OIl]{2,3})(?![A-Za-z0-9/\\-])""")
    private val ALPHA_PREFIX_DIGITS_REGEX = Regex("""^([a-z]+)0*(\d+)$""")
    private val NOISE_TOKEN_REGEX = Regex(
        """\b(?:basic|stage(?:\s*[0-9Il]{1,2})?|restored|trainer|item|supporter|stadium|pok[eé]mon\s*tool|tool|special\s*energy|basic\s*energy|ace\s*spec|future|ancient|rapid\s*strike|single\s*strike|fusion\s*strike|tera)\b""",
        RegexOption.IGNORE_CASE
    )
    private val EVOLVES_LINE_REGEX = Regex("""^(?:evolves\s+from|put\s+.+\s+on\s+the)\b.*$""", RegexOption.IGNORE_CASE)
    private val HP_ANYWHERE_REGEX = Regex("""\b(?:HP\s*[0-9OIl]{1,3}|[0-9OIl]{2,3}\s*HP|HP)\b""", RegexOption.IGNORE_CASE)
    private val DIGITS_TAIL_REGEX = Regex("""\s+\d{2,3}\s*$""")

    fun extractNumberCandidates(rawBottomText: String): List<String> {
        if (rawBottomText.isBlank()) return emptyList()
        val results = LinkedHashSet<String>()

        SLASH_NUMBER_REGEX.findAll(rawBottomText).forEach { match ->
            val leftRaw = match.groupValues[1].trim().uppercase()
            val left = fixMixedAlphaNumericToken(leftRaw)
            val rightRaw = match.groupValues[2].trim().uppercase()
            val right = if (rightRaw.contains('-')) {
                rightRaw
            } else if (rightRaw.any { it.isLetter() && it !in setOf('O', 'I', 'L', 'Q') }) {
                fixMixedAlphaNumericToken(rightRaw)
            } else {
                fixOcrDigits(rightRaw)
            }
            if (left.any { it.isDigit() }) {
                results.add("$left/$right")
                results.add(left)
            }
        }

        PROMO_NUMBER_REGEX.findAll(rawBottomText).forEach { match ->
            val prefix = match.groupValues[1].uppercase()
            val num = fixOcrDigits(match.groupValues[2])
            if (num.any { it.isDigit() }) {
                if (prefix == "PROMO") {
                    results.add(num)
                    results.add("PROMO $num")
                } else {
                    results.add("$prefix$num")
                    results.add("$prefix $num")
                }
            }
        }

        TRAILING_PROMO_REGEX.findAll(rawBottomText).forEach { match ->
            val num = fixOcrDigits(match.groupValues[1])
            if (num.any { it.isDigit() }) {
                results.add(num)
                results.add("PROMO $num")
            }
        }

        val withoutCopyright = rawBottomText.replace(Regex("""©?\s*(?:199\d|20[0-3]\d)\b"""), " ")

        // Always extract zero-padded 3-digit numbers (e.g. "049", "001") — very strong promo/collector signal
        ZERO_PADDED_NUMBER_REGEX.findAll(withoutCopyright).forEach { match ->
            val num = fixOcrDigits(match.groupValues[1])
            val intVal = num.toIntOrNull()
            if (intVal != null && intVal in 1..999) {
                results.add(num)
            }
        }

        // If no slash or prefixed promo code was found, also look for standalone 2-3 digit promo numbers (e.g. "49")
        if (results.isEmpty()) {
            STANDALONE_NUMBER_REGEX.findAll(withoutCopyright).forEach { match ->
                val num = fixOcrDigits(match.groupValues[1])
                val intVal = num.toIntOrNull()
                if (intVal != null && intVal in 1..999) {
                    results.add(num)
                }
            }
        }

        return results.toList()
    }

    private fun fixMixedAlphaNumericToken(raw: String): String {
        val m = Regex("""^([A-Z]{1,4})([0-9OIl|SBDZQ]{1,4})$""").matchEntire(raw)
        return if (m != null) {
            m.groupValues[1] + fixOcrDigits(m.groupValues[2])
        } else {
            fixOcrDigits(raw)
        }
    }

    fun extractNameCandidate(rawTopText: String): String? =
        extractNameCandidates(rawTopText).firstOrNull()

    fun extractNameCandidates(rawTopText: String): List<String> {
        if (rawTopText.isBlank()) return emptyList()
        val cleanedLines = ArrayList<String>()

        for (rawLine in rawTopText.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.length < 2) continue
            if (EVOLVES_LINE_REGEX.matches(trimmed)) continue

            var cleaned = HP_ANYWHERE_REGEX.replace(trimmed, " ")
            cleaned = NOISE_TOKEN_REGEX.replace(cleaned, " ")
            cleaned = DIGITS_TAIL_REGEX.replace(cleaned, "").trim()

            cleaned = cleaned
                .replace(Regex("""[^A-Za-z0-9\u3040-\u30FF\u4E00-\u9FFF\s'\-\.éÉ]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()

            if (cleaned.length < 3) continue
            if (cleaned.all { it.isDigit() || it == ' ' }) continue
            if (EVOLVES_LINE_REGEX.matches(cleaned)) continue
            cleanedLines.add(cleaned)
            if (cleanedLines.size >= 5) break
        }

        val results = LinkedHashSet<String>(cleanedLines)
        // Also join adjacent top lines for multi-line names (e.g. "Mega\nGardevoir ex", "Team Rocket's\nMewtwo ex")
        for (i in 0 until cleanedLines.size - 1) {
            val joined = "${cleanedLines[i]} ${cleanedLines[i + 1]}".trim()
            if (joined.length in 5..36) {
                results.add(joined)
            }
        }
        return results.toList()
    }

    fun match(
        rawBottomText: String,
        rawTopText: String,
        fingerprint: VisualFingerprint?,
        catalogCards: List<CardCatalogEntity>,
        visualHashes: List<CardVisualHashEntity>
    ): ScanMatchResult {
        if (catalogCards.isEmpty()) {
            return ScanMatchResult(emptyList(), false, null, null)
        }

        val numberTokens = extractNumberCandidates(rawBottomText)
        val rawNameCandidates = extractNameCandidates(rawTopText)
        val normalizedNameCandidates = rawNameCandidates
            .map { normalizeName(it) }
            .filter { it.length >= 3 }
            .distinct()
        val detectedName = rawNameCandidates.firstOrNull()

        val hashByCardId = HashMap<String, CardVisualHashEntity>(visualHashes.size * 2)
        for (h in visualHashes) {
            hashByCardId[h.cardId] = h
        }
        val cardById = HashMap<String, CardCatalogEntity>(catalogCards.size * 2)
        for (c in catalogCards) {
            cardById[c.cardId] = c
        }

        // Step 2: Fast OCR filter (fuzzy number + fuzzy name) to narrow ~20k cards to top candidates
        val candidateIds = LinkedHashSet<String>(128)
        val ocrScores = HashMap<String, Pair<Float, Float>>(128)

        if (numberTokens.isNotEmpty() || normalizedNameCandidates.isNotEmpty()) {
            val scoredOcr = ArrayList<Pair<String, Float>>(128)
            for (card in catalogCards) {
                val numScore = if (numberTokens.isNotEmpty()) scoreCardNumber(card, numberTokens) else 0f
                val nameScore = if (normalizedNameCandidates.isNotEmpty()) {
                    normalizedNameCandidates.maxOf { scoreCardName(card, it) }
                } else {
                    0f
                }
                val combinedOcr = numScore + nameScore
                if (combinedOcr >= 14f) {
                    ocrScores[card.cardId] = numScore to nameScore
                    scoredOcr.add(card.cardId to combinedOcr)
                }
            }
            scoredOcr.sortByDescending { it.second }
            // Keep up to 250 OCR candidates so popular Pokémon (e.g. 150+ Pikachus) all get ranked by visual dHash!
            for (i in 0 until min(250, scoredOcr.size)) {
                candidateIds.add(scoredOcr[i].first)
            }
        }

        // Step 3: Perceptual dHash scan across all visual hashes (takes <2ms for 20k cards)
        // Strict threshold (bestD <= 16) so random non-card photos don't pull in noise candidates.
        if (fingerprint != null && visualHashes.isNotEmpty()) {
            val topVisual = ArrayList<Pair<String, Int>>(64)
            for (h in visualHashes) {
                if (!cardById.containsKey(h.cardId)) continue
                val dArt = CardVisualHasher.hammingDistance(fingerprint.artDHash, h.artDHash)
                val dFull = CardVisualHasher.hammingDistance(fingerprint.fullDHash, h.fullDHash)
                val bestD = min(dArt, dFull)
                if (bestD <= 16) {
                    topVisual.add(h.cardId to bestD)
                }
            }
            topVisual.sortBy { it.second }
            for (i in 0 until min(25, topVisual.size)) {
                candidateIds.add(topVisual[i].first)
            }
        }

        if (candidateIds.isEmpty()) {
            return ScanMatchResult(
                topMatches = emptyList(),
                isConfidentSingleMatch = false,
                detectedNumber = numberTokens.firstOrNull(),
                detectedName = detectedName
            )
        }

        // Step 4: Full combined scoring on the narrowed candidate pool with strict evidence gate
        val finalMatches = ArrayList<ScoredCardMatch>(candidateIds.size)
        for (cardId in candidateIds) {
            val card = cardById[cardId] ?: continue
            val cachedOcr = ocrScores[cardId]
            val numScore = cachedOcr?.first ?: if (numberTokens.isNotEmpty()) scoreCardNumber(card, numberTokens) else 0f
            val nameScore = cachedOcr?.second ?: if (normalizedNameCandidates.isNotEmpty()) {
                normalizedNameCandidates.maxOf { scoreCardName(card, it) }
            } else {
                0f
            }

            var visualScore = 0f
            var bestHamming: Int? = null
            var colorDist = 64
            if (fingerprint != null) {
                val hash = hashByCardId[cardId]
                if (hash != null) {
                    val dArt = CardVisualHasher.hammingDistance(fingerprint.artDHash, hash.artDHash)
                    val dFull = CardVisualHasher.hammingDistance(fingerprint.fullDHash, hash.fullDHash)
                    val bestD = min(dArt, dFull)
                    bestHamming = bestD
                    colorDist = CardVisualHasher.colorDistance(fingerprint.colorSignature, hash.colorSignature)
                    // Steeper curve: 0 bits -> 50 pts, 10 bits -> ~31 pts, 16 bits -> ~19 pts, 26+ bits -> 0 pts
                    val hashPts = ((26f - bestD).coerceAtLeast(0f) / 26f) * 50f
                    val colorPts = ((20f - colorDist).coerceAtLeast(0f) / 20f) * 8f
                    visualScore = hashPts + colorPts
                }
            }

            // JP priority: boost number match when card is Japanese (Latin OCR often misses JP name)
            val isJp = card.language.equals("ja", ignoreCase = true) || card.language.equals("jp", ignoreCase = true)
            val effectiveNumScore = if (isJp && numScore >= 35f) numScore * 1.15f else numScore

            // Strict per-signal verification: never show a card that didn't genuinely match
            // at least a collector code, a card name, or a strong visual hash.
            val hasNumberEvidence = effectiveNumScore >= 32f
            val hasStrongNameEvidence = nameScore >= 24f
            val hasCombinedNameEvidence = nameScore >= 18f &&
                (effectiveNumScore >= 20f || (bestHamming != null && bestHamming <= 22))
            val hasStrongVisualEvidence = bestHamming != null && bestHamming <= 14 && colorDist <= 18 && visualScore >= 28f

            val totalScore = effectiveNumScore + nameScore + visualScore
            if ((hasNumberEvidence || hasStrongNameEvidence || hasCombinedNameEvidence || hasStrongVisualEvidence) && totalScore >= 24f) {
                val confidence = ((totalScore / 115f) * 100f).toInt().coerceIn(15, 99)
                finalMatches.add(
                    ScoredCardMatch(
                        card = card,
                        score = totalScore,
                        confidencePercent = confidence,
                        numberScore = effectiveNumScore,
                        nameScore = nameScore,
                        visualScore = visualScore,
                        bestHamming = bestHamming
                    )
                )
            }
        }

        finalMatches.sortByDescending { it.score }
        val top1Raw = finalMatches.firstOrNull()
        // Drop weak tail noise that is far below the #1 match
        val filteredTop = if (top1Raw != null && top1Raw.score >= 55f) {
            finalMatches.filter { it.score >= top1Raw.score * 0.55f }
        } else {
            finalMatches
        }
        val top3 = filteredTop.take(3)

        val top1 = top3.getOrNull(0)
        val top2 = top3.getOrNull(1)
        val isConfident = top1 != null &&
            top1.score >= 68f &&
            (top2 == null || (top1.score - top2.score) >= 15f)

        return ScanMatchResult(
            topMatches = top3,
            isConfidentSingleMatch = isConfident,
            detectedNumber = numberTokens.firstOrNull(),
            detectedName = detectedName
        )
    }

    internal fun scoreCardNumber(card: CardCatalogEntity, tokens: List<String>): Float {
        val cardDisp = normalizeNumberToken(card.displayNumber)
        val cardLocal = normalizeNumberToken(card.localId)
        val cardDispCompact = normalizePromoCompact(cardDisp)
        val cardLocalCompact = normalizePromoCompact(cardLocal)
        val cardLocalTrimmed = cardLocal.trimStart('0').ifEmpty { cardLocal }
        val cardSetCount = if (card.setCardCount > 0) card.setCardCount.toString() else ""
        val isPromoCard = card.setCardCount == 0 ||
            card.rarity.contains("promo", ignoreCase = true) ||
            card.setName.contains("promo", ignoreCase = true)

        var best = 0f
        for (rawToken in tokens) {
            val token = normalizeNumberToken(rawToken)
            if (token.isEmpty()) continue
            val tokenCompact = normalizePromoCompact(token)

            // Exact full displayNumber or prefixed promo match (e.g. "001/132", "214/s-p", "swsh203", "svp001")
            if (cardDisp.isNotEmpty() && (token == cardDisp || tokenCompact == cardDispCompact)) {
                best = max(best, 55f)
                continue
            }

            // Prefixed promo match against localId (e.g. "swsh203" == "swsh203" or "svp001" == "svp1")
            if (tokenCompact.any { it.isLetter() } && tokenCompact.any { it.isDigit() } &&
                cardLocalCompact.isNotEmpty() && tokenCompact == cardLocalCompact
            ) {
                best = max(best, 52f)
                continue
            }

            if (token.contains('/') && cardDisp.contains('/')) {
                val tLeft = token.substringBefore('/').trimStart('0').ifEmpty { "0" }
                val tRight = token.substringAfter('/').trimStart('0').ifEmpty { "0" }
                val cLeft = cardDisp.substringBefore('/').trimStart('0').ifEmpty { "0" }
                val cRight = cardDisp.substringAfter('/').trimStart('0').ifEmpty { "0" }

                if (tLeft == cLeft && tRight == cRight) {
                    best = max(best, 55f)
                    continue
                }
                val distFull = levenshtein(token, cardDisp)
                if (distFull == 1) {
                    best = max(best, 44f)
                    continue
                }
                if (tLeft == cLeft && levenshtein(tRight, cRight) <= 1) {
                    best = max(best, 42f)
                    continue
                }
                if (tRight == cRight && levenshtein(tLeft, cLeft) <= 1) {
                    best = max(best, 34f)
                    continue
                }
                if (distFull == 2 && cardDisp.length >= 5) {
                    best = max(best, 26f)
                    continue
                }
            }

            // Local number / bare promo number match (e.g. "049" / "49" matching "049", "49", "SVP 049", "MEP 049", "SWSH049")
            val isExplicitPromoToken = token.startsWith("promo")
            val cleanBareToken = token.removePrefix("promo").substringBefore('/').trimStart('0').ifEmpty { token }
            val cardNumericTail = cardLocal.filter { it.isDigit() }.trimStart('0')
            val matchesLocalExact = cardLocal.isNotEmpty() && (token == cardLocal || cleanBareToken == cardLocalTrimmed)
            val matchesPromoNumericTail = isPromoCard &&
                cleanBareToken.all { it.isDigit() } &&
                cardNumericTail.isNotEmpty() &&
                cleanBareToken == cardNumericTail

            if (matchesLocalExact || matchesPromoNumericTail) {
                val score = when {
                    cardSetCount.isNotEmpty() && token.contains("/$cardSetCount") -> 46f
                    isPromoCard && isExplicitPromoToken -> 48f
                    isPromoCard && matchesLocalExact -> 42f
                    isPromoCard -> 36f
                    else -> 28f
                }
                best = max(best, score)
                continue
            }
            if (cardLocalCompact.length >= 4 && levenshtein(tokenCompact, cardLocalCompact) == 1) {
                best = max(best, 34f)
            } else if (cardLocal.length >= 3 && levenshtein(token, cardLocal) == 1) {
                best = max(best, 24f)
            }
        }
        return best
    }

    private fun normalizePromoCompact(token: String): String {
        val clean = token.replace("-", "").replace(" ", "")
        val m = ALPHA_PREFIX_DIGITS_REGEX.matchEntire(clean)
        return if (m != null) "${m.groupValues[1]}${m.groupValues[2]}" else clean
    }

    internal fun scoreCardName(card: CardCatalogEntity, normalizedQuery: String): Float {
        val cardName = normalizeName(card.name)
        if (cardName.isEmpty()) return 0f

        if (cardName == normalizedQuery) return 30f
        if (cardName.startsWith(normalizedQuery) || normalizedQuery.startsWith(cardName)) {
            val ratio = min(cardName.length, normalizedQuery.length).toFloat() / max(cardName.length, normalizedQuery.length)
            if (ratio >= 0.6f) return 24f
        }
        if (cardName.contains(normalizedQuery) && normalizedQuery.length >= 4) return 20f

        // Compare base name without variant suffix in parentheses (e.g. "Bulbasaur")
        val baseName = normalizeName(card.name.substringBefore('('))
        if (baseName.isNotEmpty() && baseName == normalizedQuery) return 28f

        val maxLen = max(baseName.length, normalizedQuery.length)
        if (maxLen >= 4) {
            val dist = levenshtein(baseName, normalizedQuery)
            val similarity = 1f - (dist.toFloat() / maxLen)
            if (similarity >= 0.72f) {
                return similarity * 26f
            }
        }
        return 0f
    }

    internal fun fixOcrDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            when (ch) {
                'O', 'o', 'Q', 'D' -> sb.append('0')
                'I', 'l', '|' -> sb.append('1')
                'S' -> sb.append('5')
                'B' -> sb.append('8')
                'Z' -> sb.append('2')
                else -> sb.append(ch.uppercaseChar())
            }
        }
        return sb.toString()
    }

    internal fun normalizeNumberToken(raw: String): String {
        return raw.trim().lowercase().replace(" ", "")
    }

    internal fun normalizeName(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace("é", "e")
            .replace(Regex("""[^a-z0-9\u3040-\u30FF\u4E00-\u9FFF]"""), "")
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
