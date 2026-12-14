package com.example.scanner

import com.example.data.local.CardCatalogEntity
import com.example.domain.model.OcrMatchResolution
import com.example.domain.model.ScoredOcrCandidate
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.isBasicEnergy
import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

object OcrCandidateScorer {

    private val shortOrSuffixRegex = Regex("""\s+(?:ex|gx|v|vmax|vstar|lv\.?x)$""")
    private val subsetAlphaPrefixRegex = Regex("""^([A-Z]{1,4})\d+$""")
    private val combiningMarksRegex = Regex("""\p{Mn}+""")
    private val nonLatinAlnumSpaceRegex = Regex("""[^a-z0-9\s]""")
    private val whitespaceRegex = Regex("""\s+""")
    private val cjkPunctuationRegex = Regex("""[\s・\-:：.。、,「」『』()\[\]【】]""")

    fun evaluate(
        parsed: ParsedOcrFrame,
        rawCandidates: List<CardCatalogEntity>,
        preferredSetIds: Set<String> = emptySet(),
        countMatchingSetIds: Set<String> = emptySet()
    ): OcrMatchResolution {
        val validCandidates = rawCandidates
            .distinctBy { it.cardId }
            .filterNot { it.isBasicEnergy() }

        val hadBasicEnergyOnly = rawCandidates.isNotEmpty() && validCandidates.isEmpty()
        if (hadBasicEnergyOnly || (validCandidates.isEmpty() && parsed.isLikelyBasicEnergyOcr)) {
            return OcrMatchResolution.FilteredBasicEnergy
        }
        if (validCandidates.isEmpty()) {
            return OcrMatchResolution.NoMatch
        }

        val rawFullLower = parsed.fullNumber?.trim()?.lowercase().orEmpty()
        val rawLocalLower = parsed.localNumber?.trim()?.lowercase().orEmpty()
        val normFullLower = (parsed.normalizedFullNumber ?: parsed.fullNumber?.let(CardOcrParser::normalizeCardCode))
            ?.trim()?.lowercase().orEmpty()
        val normLocalLower = (parsed.normalizedLocalNumber ?: parsed.localNumber?.let(CardOcrParser::normalizeCardCode))
            ?.trim()?.lowercase().orEmpty()
        val denominatorUpper = parsed.rawSetDenominator?.trim()?.uppercase().orEmpty()
        val subsetAlphaPrefix = subsetAlphaPrefixRegex.find(denominatorUpper)?.groupValues?.get(1)?.lowercase()
        val setHintLower = parsed.setCodeHint?.trim()?.lowercase()

        val inferredScript = if (parsed.detectedTitleScript != OcrTitleScript.NONE) {
            parsed.detectedTitleScript
        } else {
            CardOcrParser.classifyListScript(parsed.nameCandidates)
        }
        val isCjkOcrTitle = inferredScript == OcrTitleScript.JAPANESE

        val cleanLatinOcrNames = parsed.nameCandidates
            .filter { !containsCjkOrKana(it) }
            .map { normalizeNameText(it) }
            .filter { it.length >= 3 }
        val cleanCjkOcrNames = parsed.nameCandidates
            .filter { containsCjkOrKana(it) }
            .map { normalizeCjkNameText(it) }
            .filter { it.length >= 2 }

        // First check how many candidates match the code so we know whether duplicate set numbers exist
        val numberMatchById = validCandidates.associate { card ->
            card.cardId to computeNumberMatch(
                card = card,
                rawFullLower = rawFullLower,
                rawLocalLower = rawLocalLower,
                normFullLower = normFullLower,
                normLocalLower = normLocalLower,
                setHintLower = setHintLower
            )
        }
        val duplicateNumberCandidates = numberMatchById.values.count { it.points > 0 } > 1

        val scored = validCandidates.map { card ->
            val reasons = mutableListOf<String>()
            var score = 0

            val numberEval = numberMatchById[card.cardId] ?: NumberEval(0, false, null)
            score += numberEval.points
            numberEval.label?.let { reasons.add(it) }

            var setMatched = false
            val setLower = card.effectiveApiSetId().lowercase()
            val apiCardSetPrefix = card.effectiveApiCardId().substringBefore("-", "").lowercase()
            if (setLower in preferredSetIds ||
                (apiCardSetPrefix.isNotEmpty() && apiCardSetPrefix in preferredSetIds) ||
                (setHintLower != null && (setLower == setHintLower || apiCardSetPrefix == setHintLower))
            ) {
                score += 85
                setMatched = true
                reasons.add("set:${apiCardSetPrefix.ifEmpty { setLower }}")
            }

            if (parsed.expectedSetCount != null && parsed.expectedSetCount > 0) {
                if (card.setCardCount == parsed.expectedSetCount ||
                    setLower in countMatchingSetIds ||
                    (apiCardSetPrefix.isNotEmpty() && apiCardSetPrefix in countMatchingSetIds)
                ) {
                    score += 65
                    setMatched = true
                    reasons.add("liczba:${parsed.expectedSetCount}")
                } else if (card.setCardCount > 0) {
                    score -= 38
                }
            } else if (!subsetAlphaPrefix.isNullOrBlank()) {
                val cardLocalLower = card.localId.trim().lowercase()
                if (cardLocalLower.startsWith(subsetAlphaPrefix)) {
                    score += 45
                    setMatched = true
                    reasons.add("subset:$subsetAlphaPrefix")
                } else if (cardLocalLower.all { it.isDigit() }) {
                    score -= 35
                }
            }

            val cardHasCjkName = containsCjkOrKana(card.name)
            var bestSimilarity = 0.0

            if (cardHasCjkName && cleanCjkOcrNames.isNotEmpty()) {
                val normalizedCjkCardName = normalizeCjkNameText(card.name)
                bestSimilarity = bestCjkNameSimilarity(normalizedCjkCardName, cleanCjkOcrNames)
                when {
                    bestSimilarity >= 0.90 -> {
                        score += 60
                        reasons.add("tytuł≈${(bestSimilarity * 100).toInt()}%")
                    }
                    bestSimilarity >= 0.72 -> {
                        score += 42
                        reasons.add("tytuł≈${(bestSimilarity * 100).toInt()}%")
                    }
                    bestSimilarity >= 0.50 -> {
                        score += 20
                        reasons.add("tytuł≈${(bestSimilarity * 100).toInt()}%")
                    }
                    cleanCjkOcrNames.any { it.length >= 3 } && bestSimilarity < 0.28 -> {
                        if (duplicateNumberCandidates) {
                            score -= 40
                        } else if (!setMatched) {
                            score -= 20
                        }
                    }
                }
            } else if (!cardHasCjkName && isCjkOcrTitle && cleanCjkOcrNames.isNotEmpty()) {
                // Non-empty JA/ZH title detected in Title Zone against an English-only catalog candidate:
                // treat as positive title presence confirmation without penalizing lack of Latin match.
                if (numberEval.matched) {
                    score += 16
                    reasons.add("tytuł:JA")
                }
            } else if (!cardHasCjkName && cleanLatinOcrNames.isNotEmpty()) {
                val normalizedCardName = normalizeNameText(card.name)
                bestSimilarity = bestNameSimilarity(normalizedCardName, cleanLatinOcrNames)
                val isVeryShortName = normalizedCardName.length <= 6
                val hasSubstantialOcrName = cleanLatinOcrNames.any { it.length >= 5 }

                if (normalizedCardName.isNotEmpty()) {
                    if (isVeryShortName) {
                        // Be conservative with short names (e.g. "Switch", "Potion", "Mew")
                        if (bestSimilarity >= 0.82) {
                            score += 38
                            reasons.add("nazwa≈${(bestSimilarity * 100).toInt()}%")
                        } else if (hasSubstantialOcrName && bestSimilarity < 0.25 && (!setMatched || duplicateNumberCandidates)) {
                            score -= 25
                        }
                    } else {
                        when {
                            bestSimilarity >= 0.90 -> {
                                score += 60
                                reasons.add("nazwa≈${(bestSimilarity * 100).toInt()}%")
                            }
                            bestSimilarity >= 0.74 -> {
                                score += 42
                                reasons.add("nazwa≈${(bestSimilarity * 100).toInt()}%")
                            }
                            bestSimilarity >= 0.56 -> {
                                score += 20
                                reasons.add("nazwa≈${(bestSimilarity * 100).toInt()}%")
                            }
                            hasSubstantialOcrName && bestSimilarity < 0.32 -> {
                                if (duplicateNumberCandidates) {
                                    score -= 42
                                } else if (!setMatched) {
                                    score -= 22
                                }
                            }
                        }
                    }
                }
            }

            ScoredOcrCandidate(
                card = card,
                score = score,
                nameSimilarity = bestSimilarity,
                numberMatched = numberEval.matched,
                setMatched = setMatched,
                matchReason = reasons.joinToString(" · ")
            )
        }.sortedWith(
            compareByDescending<ScoredOcrCandidate> { it.score }
                .thenByDescending { it.numberMatched }
                .thenByDescending { it.setMatched }
                .thenByDescending { it.nameSimilarity }
        )

        val best = scored.first()
        val second = scored.getOrNull(1)
        val hasNameContradiction = hasSubstantialContradiction(
            candidate = best,
            cleanLatinOcrNames = cleanLatinOcrNames,
            cleanCjkOcrNames = cleanCjkOcrNames
        )

        val isConfident = when {
            best.numberMatched && best.score >= 85 && (second == null || best.score - second.score >= 25) -> true
            scored.size == 1 && best.numberMatched && best.score >= 68 && !hasNameContradiction -> true
            !best.numberMatched && best.nameSimilarity >= 0.92 &&
                (cleanLatinOcrNames.any { it.length >= 6 } || cleanCjkOcrNames.any { it.length >= 3 }) &&
                (second == null || best.score - second.score >= 30) -> true
            else -> false
        }

        if (isConfident) {
            return OcrMatchResolution.Confident(best)
        }

        val plausible = scored.filter { it.score >= 28 || it.numberMatched || it.nameSimilarity >= 0.65 }
        if (plausible.isEmpty()) {
            return OcrMatchResolution.NoMatch
        }

        val reason = when {
            second != null && best.score - second.score < 25 ->
                "Kilka kart pasuje do odczytanego kodu — wybierz właściwą kartę"
            hasNameContradiction ->
                "Nazwa karty z OCR nie potwierdza numeru — sprawdź lub wybierz ręcznie"
            else ->
                "Niska pewność odczytu OCR — popraw kąt lub wybierz kartę"
        }
        return OcrMatchResolution.Ambiguous(
            candidates = plausible.take(5),
            reason = reason
        )
    }

    private data class NumberEval(
        val points: Int,
        val matched: Boolean,
        val label: String?
    )

    private fun computeNumberMatch(
        card: CardCatalogEntity,
        rawFullLower: String,
        rawLocalLower: String,
        normFullLower: String,
        normLocalLower: String,
        setHintLower: String?
    ): NumberEval {
        val cardFull = card.displayNumber.trim().lowercase()
        val cardLocal = card.localId.trim().lowercase()
        val cardNormFull = CardOcrParser.normalizeCardCode(card.displayNumber).lowercase()
        val cardNormLocal = CardOcrParser.normalizeCardCode(card.localId).lowercase()

        if (rawFullLower.isNotEmpty() && cardFull == rawFullLower) {
            return NumberEval(70, true, "nr:${card.displayNumber}")
        }
        if (rawLocalLower.isNotEmpty() && cardLocal == rawLocalLower) {
            return NumberEval(48, true, "local:${card.localId}")
        }
        if (normFullLower.isNotEmpty() && cardNormFull == normFullLower) {
            return NumberEval(42, true, "norm:${card.displayNumber}")
        }
        if (normLocalLower.isNotEmpty() && cardNormLocal == normLocalLower) {
            return NumberEval(34, true, "normLocal:${card.localId}")
        }
        if (!setHintLower.isNullOrBlank() && normLocalLower.isNotEmpty()) {
            val strippedCardLocal = cardLocal.removePrefix(setHintLower)
            if (strippedCardLocal.isNotEmpty() &&
                CardOcrParser.normalizeCardCode(strippedCardLocal).lowercase() == normLocalLower
            ) {
                return NumberEval(32, true, "promo:${card.localId}")
            }
            val combinedNorm = CardOcrParser.normalizeCardCode("$setHintLower$normLocalLower").lowercase()
            if (cardNormLocal == combinedNorm || cardNormFull == combinedNorm) {
                return NumberEval(32, true, "promo:${card.localId}")
            }
        }
        return NumberEval(0, false, null)
    }

    private fun hasSubstantialContradiction(
        candidate: ScoredOcrCandidate,
        cleanLatinOcrNames: List<String>,
        cleanCjkOcrNames: List<String>
    ): Boolean {
        val cardHasCjk = containsCjkOrKana(candidate.card.name)
        if (cardHasCjk) {
            if (cleanCjkOcrNames.none { it.length >= 3 }) return false
            val cardLen = normalizeCjkNameText(candidate.card.name).length
            if (cardLen < 2) return false
            return candidate.nameSimilarity < 0.28 && !candidate.setMatched
        }
        // Only check Latin contradiction against Latin catalog cards when Latin OCR names exist
        if (cleanLatinOcrNames.none { it.length >= 5 }) return false
        val cardNameLen = normalizeNameText(candidate.card.name).length
        if (cardNameLen < 3) return false
        return if (cardNameLen <= 6) {
            candidate.nameSimilarity < 0.25 && !candidate.setMatched
        } else {
            candidate.nameSimilarity < 0.32 && !candidate.setMatched
        }
    }

    internal fun containsCjkOrKana(input: String): Boolean =
        input.any { CardOcrParser.isCjkOrKanaChar(it) }

    internal fun normalizeNameText(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace(combiningMarksRegex, "")
            .lowercase()
        return decomposed
            .replace(nonLatinAlnumSpaceRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    internal fun normalizeCjkNameText(input: String): String {
        val nfkc = Normalizer.normalize(input, Normalizer.Form.NFKC).lowercase()
        return nfkc
            .replace(cjkPunctuationRegex, "")
            .trim()
    }

    internal fun bestCjkNameSimilarity(
        normalizedCjkCardName: String,
        normalizedCjkOcrCandidates: List<String>
    ): Double {
        if (normalizedCjkCardName.isEmpty() || normalizedCjkOcrCandidates.isEmpty()) return 0.0
        var best = 0.0
        for (ocr in normalizedCjkOcrCandidates) {
            if (ocr == normalizedCjkCardName) return 1.0
            val maxLen = max(ocr.length, normalizedCjkCardName.length)
            val dist = levenshteinDistance(ocr, normalizedCjkCardName)
            var sim = 1.0 - (dist.toDouble() / maxLen.toDouble())
            if (min(ocr.length, normalizedCjkCardName.length) >= 2 &&
                (normalizedCjkCardName.contains(ocr) || ocr.contains(normalizedCjkCardName))
            ) {
                sim = max(sim, 0.85)
            }
            best = max(best, sim)
        }
        return best
    }

    internal fun bestNameSimilarity(
        normalizedCardName: String,
        normalizedOcrCandidates: List<String>
    ): Double {
        if (normalizedCardName.isEmpty() || normalizedOcrCandidates.isEmpty()) return 0.0
        val cardBase = normalizedCardName.replace(shortOrSuffixRegex, "").trim()

        var best = 0.0
        for (ocr in normalizedOcrCandidates) {
            if (ocr == normalizedCardName) return 1.0
            val fullSim = combinedStringSimilarity(ocr, normalizedCardName)
            val baseSim = if (cardBase.isNotEmpty() && cardBase != normalizedCardName) {
                val ocrBase = ocr.replace(shortOrSuffixRegex, "").trim()
                combinedStringSimilarity(ocrBase, cardBase) * 0.94
            } else {
                0.0
            }
            best = max(best, max(fullSim, baseSim))
        }
        return best
    }

    private fun combinedStringSimilarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0

        val maxLen = max(a.length, b.length)
        val dist = levenshteinDistance(a, b)
        val editSim = 1.0 - (dist.toDouble() / maxLen.toDouble())

        val tokensA = a.split(" ").filter { it.length >= 2 }.toSet()
        val tokensB = b.split(" ").filter { it.length >= 2 }.toSet()
        val tokenSim = if (tokensA.isNotEmpty() && tokensB.isNotEmpty()) {
            val intersect = tokensA.intersect(tokensB).size.toDouble()
            val union = tokensA.union(tokensB).size.toDouble()
            intersect / union
        } else {
            0.0
        }

        // Do not let token overlap inflate very short 1-token names falsely
        return if (min(a.length, b.length) <= 6) {
            editSim
        } else {
            max(editSim, (editSim * 0.65) + (tokenSim * 0.35))
        }
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m

        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..n) {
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
        return prev[n]
    }
}
