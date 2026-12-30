package com.example.domain.model

import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedProductEntity
import com.example.data.local.SetEntity

enum class CardVariant(val labelPl: String, val shortCode: String) {
    NORMAL("Normal", "STD"),
    HOLO("Holo", "HOLO"),
    REVERSE_HOLO("Reverse Holo", "REV"),
    FIRST_EDITION("1st Edition", "1ST")
}

enum class CardCondition(val label: String, val fullNamePl: String) {
    NM("NM", "Near Mint"),
    LP("LP", "Lightly Played"),
    MP("MP", "Moderately Played"),
    HP("HP", "Heavily Played"),
    DMG("DMG", "Damaged")
}

enum class ChartRange(val label: String, val days: Int?) {
    D7("7D", 7),
    D30("1M", 30),
    D90("3M", 90),
    ALL("MAX", null)
}

data class ItemPriceTrend(
    val deltaPln: Double,
    val deltaPercent: Double
) {
    companion object {
        fun key(itemType: String, itemId: String): String = "$itemType|$itemId"
        fun holoCardKey(cardId: String): String = "card_holo|$cardId"
    }
}

/**
 * Deterministic Demo Mode generator (enabled only via Developer Settings -> demo_mode_enabled).
 * Produces realistic, gentle fluctuations (mix of small gains, small dips, and ~10% flat 0%)
 * so charts, AVG/LOW/HOLO switching, and tile trend layouts can be visually tested anytime.
 */
object DemoDataGenerator {
    private fun seededRandom(seedKey: String): java.util.Random {
        var h = 1125899906842597L
        for (ch in seedKey) {
            h = 31L * h + ch.code.toLong()
        }
        return java.util.Random(h)
    }

    fun portfolioChartPoints(
        baseValuePln: Double,
        baseCostPln: Double,
        baseCount: Int,
        eurPlnRate: Double,
        priceType: CardmarketPriceType,
        days: Int = 45
    ): List<ChartPoint> {
        val rng = seededRandom("portfolio_demo_${priceType.name}")
        val startBase = if (baseValuePln > 50.0) baseValuePln else 4800.0
        val metricScale = if (priceType == CardmarketPriceType.LOW) 0.87 else 1.0
        var cur = startBase * metricScale * (0.93 + rng.nextDouble() * 0.08)
        val today = java.time.LocalDate.now()
        val rate = eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30
        val count = if (baseCount > 0) baseCount else 142
        val cost = if (baseCostPln > 20.0) baseCostPln else startBase * 0.82
        return (days - 1 downTo 0).mapIndexed { idx, daysAgo ->
            val date = today.minusDays(daysAgo.toLong()).toString()
            if (idx > 0) {
                val pctStep = (rng.nextDouble() * 0.044) - 0.021 // -2.1% .. +2.3%
                cur = (cur * (1.0 + pctStep)).coerceAtLeast(startBase * 0.65)
            }
            ChartPoint(
                dateKey = date,
                displayDate = date,
                totalCardsCount = count,
                totalValuePln = cur,
                totalValueEur = cur / rate,
                totalCostPln = cost
            )
        }
    }

    const val DEMO_HISTORY_DAYS: Int = 120

    /**
     * Generates a deterministic, gentle random walk of length [days] whose final point
     * matches [currentPricePln] exactly (so Demo Mode tile prices and chart endpoints agree).
     */
    private fun generateAnchoredSeries(
        seedKey: String,
        currentPricePln: Double,
        stepMaxPct: Double,
        days: Int = DEMO_HISTORY_DAYS
    ): DoubleArray {
        val out = DoubleArray(days)
        val rng = seededRandom(seedKey)
        var cur = 1.0
        val minBound = 0.65
        val maxBound = 1.55
        for (i in 0 until days) {
            if (i > 0) {
                val pctStep = (rng.nextDouble() * 2.0 - 1.0) * stepMaxPct
                cur = (cur * (1.0 + pctStep)).coerceIn(minBound, maxBound)
            }
            out[i] = cur
        }
        val scale = currentPricePln / out[days - 1]
        for (i in 0 until days) {
            out[i] = (out[i] * scale).coerceAtLeast(0.05)
        }
        return out
    }

    private fun rangeStartIndex(days: Int, range: ChartRange): Int {
        val backDays = when (range) {
            ChartRange.D7 -> 7
            ChartRange.D30 -> 30
            ChartRange.D90 -> 90
            ChartRange.ALL -> days - 1
        }
        return (days - 1 - backDays).coerceAtLeast(0)
    }

    fun itemPriceHistory(
        itemType: String,
        itemId: String,
        avgPln: Double?,
        lowPln: Double?,
        avgHoloPln: Double?,
        lowHoloPln: Double?,
        manualPln: Double?,
        eurPlnRate: Double,
        days: Int = DEMO_HISTORY_DAYS
    ): List<com.example.data.local.ItemPriceSnapshotEntity> {
        val today = java.time.LocalDate.now()
        val rate = eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30
        val nowMs = System.currentTimeMillis()

        val avgSeries = avgPln?.takeIf { it > 0.0 }?.let {
            generateAnchoredSeries("hist_avg|$itemType|$itemId", it, 0.015, days)
        }
        val lowSeries = lowPln?.takeIf { it > 0.0 }?.let {
            generateAnchoredSeries("hist_low|$itemType|$itemId", it, 0.017, days)
        }
        val avgHoloSeries = avgHoloPln?.takeIf { it > 0.0 }?.let {
            generateAnchoredSeries("hist_avg_holo|$itemType|$itemId", it, 0.018, days)
        }
        val lowHoloSeries = lowHoloPln?.takeIf { it > 0.0 }?.let {
            generateAnchoredSeries("hist_low_holo|$itemType|$itemId", it, 0.020, days)
        }
        val manualSeries = manualPln?.takeIf { it > 0.0 }?.let {
            generateAnchoredSeries("hist_man|$itemType|$itemId", it, 0.009, days)
        }

        return List(days) { idx ->
            val daysAgo = days - 1 - idx
            val date = today.minusDays(daysAgo.toLong()).toString()
            val curAvg = avgSeries?.get(idx)
            val curLow = lowSeries?.get(idx)
            val curAvgHolo = avgHoloSeries?.get(idx)
            val curLowHolo = lowHoloSeries?.get(idx)
            val curManual = manualSeries?.get(idx)
            val eff = curManual ?: curAvg ?: curLow ?: curAvgHolo ?: curLowHolo ?: 1.0
            com.example.data.local.ItemPriceSnapshotEntity(
                itemType = itemType,
                itemId = itemId,
                dateKey = date,
                pricePln = eff,
                eurPlnRate = rate,
                recordedAt = nowMs - daysAgo * 86_400_000L,
                avgPricePln = curAvg,
                lowPricePln = curLow,
                avgHoloPricePln = curAvgHolo,
                lowHoloPricePln = curLowHolo,
                manualPricePln = curManual
            )
        }
    }

    /**
     * Exact zero-drift counterpart of [itemPriceHistory]: uses the exact same seeded random walk
     * and range boundaries so grid tiles, collapsed "Historia ceny" headers, and expanded charts
     * ALWAYS show the identical % change for 7D / 1M / 3M / MAX.
     */
    fun trendForItem(
        itemType: String,
        itemId: String,
        pricePln: Double?,
        priceType: CardmarketPriceType,
        range: ChartRange = ChartRange.D7,
        isHolo: Boolean = false,
        isManual: Boolean = false,
        days: Int = DEMO_HISTORY_DAYS
    ): ItemPriceTrend? {
        val currentPrice = pricePln?.takeIf { it > 0.0 } ?: return null
        val (seedPrefix, stepMaxPct) = when {
            isManual -> "hist_man" to 0.009
            isHolo && priceType == CardmarketPriceType.LOW -> "hist_low_holo" to 0.020
            isHolo -> "hist_avg_holo" to 0.018
            priceType == CardmarketPriceType.LOW -> "hist_low" to 0.017
            else -> "hist_avg" to 0.015
        }
        val startIdx = rangeStartIndex(days, range)
        val rng = seededRandom("$seedPrefix|$itemType|$itemId")
        var cur = 1.0
        var startVal = 1.0
        val minBound = 0.65
        val maxBound = 1.55
        for (i in 0 until days) {
            if (i > 0) {
                val pctStep = (rng.nextDouble() * 2.0 - 1.0) * stepMaxPct
                cur = (cur * (1.0 + pctStep)).coerceIn(minBound, maxBound)
            }
            if (i == startIdx) {
                startVal = cur
            }
        }
        val endVal = cur
        if (startVal <= 0.0) return null
        val pct = ((endVal - startVal) / startVal) * 100.0
        val scale = currentPrice / endVal
        val delta = (endVal - startVal) * scale
        return ItemPriceTrend(deltaPln = delta, deltaPercent = pct)
    }
}

enum class CardLanguage(
    val labelPl: String,
    val shortBadge: String,
    val apiLanguages: List<String>
) {
    ENGLISH("Angielskie", "EN", listOf("en")),
    JAPANESE("Japońskie", "JP", listOf("ja")),
    CHINESE("Chińskie", "ZH", listOf("zh"));

    companion object {
        fun fromApiLanguage(lang: String?): CardLanguage {
            val clean = lang?.trim()?.lowercase().orEmpty()
            return when {
                clean == "ja" || clean == "jp" -> JAPANESE
                clean.startsWith("zh") || clean == "cn" -> CHINESE
                else -> ENGLISH
            }
        }
    }
}

fun scopedSetId(apiLang: String, rawSetId: String): String =
    if (apiLang == "en") rawSetId else "$apiLang:$rawSetId"

fun scopedCardId(apiLang: String, rawCardId: String): String =
    if (apiLang == "en") rawCardId else "$apiLang:$rawCardId"

fun inferApiLanguageFromScopedId(scopedId: String): String {
    val prefix = scopedId.substringBefore(":", "")
    return when {
        prefix.equals("ja", ignoreCase = true) || prefix.equals("jp", ignoreCase = true) -> "ja"
        prefix.equals("zh", ignoreCase = true) || prefix.equals("cn", ignoreCase = true) -> "zh"
        else -> "en"
    }
}

fun SetEntity.effectiveApiSetId(): String =
    apiSetId.takeIf { it.isNotBlank() } ?: setId.substringAfter(":")

fun SetEntity.displaySetCode(): String = effectiveApiSetId().uppercase()

fun SetEntity.cardLanguage(): CardLanguage = CardLanguage.fromApiLanguage(language)

fun CardCatalogEntity.effectiveApiCardId(): String =
    apiCardId.takeIf { it.isNotBlank() } ?: cardId.substringAfter(":")

fun CardCatalogEntity.effectiveApiSetId(): String =
    setId.substringAfter(":")

fun CardCatalogEntity.cardLanguage(): CardLanguage = CardLanguage.fromApiLanguage(language)

fun CardCatalogEntity.languageBadgeLabel(): String? = when (language.lowercase()) {
    "ja", "jp" -> "JP"
    "zh", "cn" -> "ZH"
    else -> null
}

private val VARIANT_PARENS_SUFFIX_REGEX = Regex("""\s*\(([^()]+)\)\s*$""")
private val VARIANT_BRACKETS_SUFFIX_REGEX = Regex("""\s*\[([^\[\]]+)\]\s*$""")
private val TRAILING_NUM_SUFFIX_REGEX = Regex("""\s*[-–]\s*[A-Za-z]{0,4}\d{1,4}(?:/[A-Za-z0-9-]+)?\s*$""")

/**
 * Grouping key for merging prints/patterns of the same card number within a set
 * (e.g. 153/217 Rayquaza, Rayquaza (Friend Ball), Rayquaza (Energy Symbol Pattern)).
 */
fun CardCatalogEntity.cardNumberGroupKey(): String {
    val disp = displayNumber.trim()
    if (disp.isNotEmpty() && disp != "—") {
        return "${setId.lowercase()}|${disp.lowercase()}"
    }
    val local = localId.trim()
    if (local.isNotEmpty()) {
        return "${setId.lowercase()}|${local.lowercase()}"
    }
    return cardId
}

/**
 * Extracts a human-readable print/pattern label for a card variant inside a grouped card number:
 * e.g. "Rayquaza (Friend Ball)" -> "Friend Ball", "Rayquaza" -> "Podstawowa".
 */
fun CardCatalogEntity.printVariantLabel(baseCardName: String? = null): String {
    val withoutNum = name.trim().replace(TRAILING_NUM_SUFFIX_REGEX, "").trim()
    val parensMatch = VARIANT_PARENS_SUFFIX_REGEX.find(withoutNum)
    if (parensMatch != null) {
        return parensMatch.groupValues[1].trim()
    }
    val bracketMatch = VARIANT_BRACKETS_SUFFIX_REGEX.find(withoutNum)
    if (bracketMatch != null) {
        return bracketMatch.groupValues[1].trim()
    }
    if (!baseCardName.isNullOrBlank()) {
        val cleanBase = baseCardName.trim().replace(TRAILING_NUM_SUFFIX_REGEX, "").trim()
        if (!withoutNum.equals(cleanBase, ignoreCase = true) &&
            withoutNum.startsWith(cleanBase, ignoreCase = true)
        ) {
            val extra = withoutNum.substring(cleanBase.length).trim(' ', '-', '–', ':', '(', ')')
            if (extra.isNotEmpty()) return extra
        }
    }
    return "Podstawowa"
}

fun CardCatalogEntity.hasExplicitPrintSuffix(): Boolean {
    val withoutNum = name.trim().replace(TRAILING_NUM_SUFFIX_REGEX, "").trim()
    return VARIANT_PARENS_SUFFIX_REGEX.containsMatchIn(withoutNum) ||
        VARIANT_BRACKETS_SUFFIX_REGEX.containsMatchIn(withoutNum)
}

/**
 * Orders prints sharing the same card number so the base (non-suffixed) card comes first,
 * followed by pattern/ball prints alphabetically.
 */
fun List<CardCatalogEntity>.sortedPrintVariants(): List<CardCatalogEntity> {
    if (size <= 1) return this
    return sortedWith(
        compareBy<CardCatalogEntity> { it.hasExplicitPrintSuffix() }
            .thenBy { it.name.length }
            .thenBy { it.name.lowercase() }
    )
}

data class CardSearchQueryParts(
    val query: String,
    val altQuery: String,
    val localOnly: String,
    val altLocalOnly: String
)

private val SLASH_QUERY_REGEX = Regex("""^([A-Za-z0-9-]+)/([A-Za-z0-9-]+)$""")
private val WHITESPACE_COLLAPSE_REGEX = Regex("""\s+""")

fun buildCardSearchQueryParts(rawQuery: String): CardSearchQueryParts {
    val clean = rawQuery.trim()
    if (clean.isEmpty()) {
        return CardSearchQueryParts("", "", "", "")
    }
    val slashMatch = SLASH_QUERY_REGEX.find(clean)
    if (slashMatch != null) {
        val num = slashMatch.groupValues[1]
        val denom = slashMatch.groupValues[2]
        val stripped = num.trimStart('0').ifEmpty { "0" }
        val padded = if (num.all { it.isDigit() } && num.length < 3) num.padStart(3, '0') else num
        val altNum = when {
            stripped != num -> stripped
            padded != num -> padded
            else -> ""
        }
        val altFull = if (altNum.isNotEmpty()) "$altNum/$denom" else ""
        return CardSearchQueryParts(
            query = clean,
            altQuery = altFull,
            localOnly = num,
            altLocalOnly = altNum
        )
    }
    if (!clean.contains(' ') && clean.any { it.isDigit() }) {
        val stripped = clean.trimStart('0').ifEmpty { "0" }
        val padded = if (clean.all { it.isDigit() } && clean.length < 3) clean.padStart(3, '0') else clean
        val alt = when {
            stripped != clean -> stripped
            padded != clean -> padded
            else -> ""
        }
        return CardSearchQueryParts(
            query = clean,
            altQuery = alt,
            localOnly = "",
            altLocalOnly = ""
        )
    }
    return CardSearchQueryParts(
        query = clean,
        altQuery = "",
        localOnly = "",
        altLocalOnly = ""
    )
}

data class CollectionEntryDetail(
    val item: CollectionItemEntity
)

data class GroupedCollectionCard(
    val card: CardCatalogEntity,
    val entries: List<CollectionEntryDetail>,
    val totalQuantity: Int,
    val latestAddedAt: Long
)

data class GroupedCollectionSealed(
    val sealed: SealedProductEntity,
    val entries: List<SealedCollectionItemEntity>,
    val totalQuantity: Int,
    val latestAddedAt: Long
)

fun SealedProductEntity.cardLanguage(): CardLanguage = CardLanguage.fromApiLanguage(language)

fun SealedProductEntity.languageBadgeLabel(): String? = when (language.lowercase()) {
    "ja" -> "JP"
    else -> null
}

data class RarityBreakdownItem(
    val rarity: String,
    val count: Int
)

data class FinishBreakdownItem(
    val variant: CardVariant,
    val count: Int
)

data class PortfolioSummary(
    val totalCopies: Int = 0,
    val uniqueCards: Int = 0,
    val sealedCopies: Int = 0,
    val uniqueSealed: Int = 0,
    val totalValuePln: Double = 0.0,
    val totalValueEur: Double = 0.0,
    val totalCostPln: Double = 0.0,
    val eurPlnRate: Double = 4.30,
    val rarityBreakdown: List<RarityBreakdownItem> = emptyList(),
    val finishBreakdown: List<FinishBreakdownItem> = emptyList()
) {
    val hasCostBasis: Boolean get() = totalCostPln > 0.0
    val profitLossPln: Double get() = if (totalValuePln > 0.0 || totalCostPln > 0.0) totalValuePln - totalCostPln else 0.0
    val profitLossPercent: Double?
        get() = if (totalCostPln > 0.0) ((totalValuePln - totalCostPln) / totalCostPln) * 100.0 else null
    val isProfit: Boolean get() = profitLossPln > 0.005
    val isLoss: Boolean get() = totalCostPln > 0.0 && profitLossPln < -0.005
}

data class ChartPoint(
    val dateKey: String,
    val displayDate: String,
    val totalCardsCount: Int,
    val totalValuePln: Double = 0.0,
    val totalValueEur: Double = 0.0,
    val totalCostPln: Double = 0.0
) {
    val hasCostBasis: Boolean get() = totalCostPln > 0.0
    val profitLossPln: Double get() = if (totalValuePln > 0.0 || totalCostPln > 0.0) totalValuePln - totalCostPln else 0.0
    val profitLossPercent: Double?
        get() = if (totalCostPln > 0.0) ((totalValuePln - totalCostPln) / totalCostPln) * 100.0 else null
    val isProfit: Boolean get() = profitLossPln > 0.005
    val isLoss: Boolean get() = totalCostPln > 0.0 && profitLossPln < -0.005
}

enum class CardmarketPriceType(val label: String) {
    AVG("Avg"),
    LOW("Low")
}

enum class MarketPriceSource(val label: String) {
    CARDMARKET("Cardmarket"),
    TCGPLAYER("TCGplayer");

    companion object {
        fun fromRaw(raw: String?): MarketPriceSource =
            if (raw.equals("TCGPLAYER", ignoreCase = true)) TCGPLAYER else CARDMARKET

        fun fromOptionalRaw(raw: String?): MarketPriceSource? = when {
            raw.equals("TCGPLAYER", ignoreCase = true) -> TCGPLAYER
            raw.equals("CARDMARKET", ignoreCase = true) -> CARDMARKET
            else -> null
        }
    }
}

fun CardCatalogEntity.effectiveMarketPriceEur(
    variant: CardVariant = CardVariant.NORMAL,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG
): Double? {
    val isHolo = variant == CardVariant.HOLO || variant == CardVariant.FIRST_EDITION || variant == CardVariant.REVERSE_HOLO
    return when (priceType) {
        CardmarketPriceType.AVG -> if (isHolo) {
            avgHoloEur?.takeIf { it > 0.0 }
                ?: trendHoloEur?.takeIf { it > 0.0 }
                ?: avg7Eur?.takeIf { it > 0.0 }
                ?: trendEur?.takeIf { it > 0.0 }
                ?: lowHoloEur?.takeIf { it > 0.0 }
                ?: lowEur?.takeIf { it > 0.0 }
        } else {
            avg7Eur?.takeIf { it > 0.0 }
                ?: trendEur?.takeIf { it > 0.0 }
                ?: lowEur?.takeIf { it > 0.0 }
                ?: avgHoloEur?.takeIf { it > 0.0 }
                ?: trendHoloEur?.takeIf { it > 0.0 }
        }
        CardmarketPriceType.LOW -> if (isHolo) {
            lowHoloEur?.takeIf { it > 0.0 }
                ?: lowEur?.takeIf { it > 0.0 }
                ?: trendHoloEur?.takeIf { it > 0.0 }
                ?: trendEur?.takeIf { it > 0.0 }
                ?: avg7Eur?.takeIf { it > 0.0 }
        } else {
            lowEur?.takeIf { it > 0.0 }
                ?: trendEur?.takeIf { it > 0.0 }
                ?: avg7Eur?.takeIf { it > 0.0 }
                ?: lowHoloEur?.takeIf { it > 0.0 }
        }
    }
}

fun CardCatalogEntity.effectiveTcgplayerPriceUsd(
    variant: CardVariant = CardVariant.NORMAL,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG
): Double? {
    val isHolo = variant == CardVariant.HOLO || variant == CardVariant.FIRST_EDITION || variant == CardVariant.REVERSE_HOLO
    return when (priceType) {
        CardmarketPriceType.AVG -> if (isHolo) {
            tcgMarketHoloUsd?.takeIf { it > 0.0 }
                ?: tcgMarketUsd?.takeIf { it > 0.0 }
                ?: tcgLowHoloUsd?.takeIf { it > 0.0 }
                ?: tcgLowUsd?.takeIf { it > 0.0 }
        } else {
            tcgMarketUsd?.takeIf { it > 0.0 }
                ?: tcgLowUsd?.takeIf { it > 0.0 }
                ?: tcgMarketHoloUsd?.takeIf { it > 0.0 }
                ?: tcgLowHoloUsd?.takeIf { it > 0.0 }
        }
        CardmarketPriceType.LOW -> if (isHolo) {
            tcgLowHoloUsd?.takeIf { it > 0.0 }
                ?: tcgMarketHoloUsd?.takeIf { it > 0.0 }
                ?: tcgLowUsd?.takeIf { it > 0.0 }
                ?: tcgMarketUsd?.takeIf { it > 0.0 }
        } else {
            tcgLowUsd?.takeIf { it > 0.0 }
                ?: tcgMarketUsd?.takeIf { it > 0.0 }
                ?: tcgLowHoloUsd?.takeIf { it > 0.0 }
                ?: tcgMarketHoloUsd?.takeIf { it > 0.0 }
        }
    }
}

fun CardCatalogEntity.resolveEffectivePriceSource(
    globalSource: MarketPriceSource = MarketPriceSource.CARDMARKET,
    variant: CardVariant = CardVariant.NORMAL,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG
): MarketPriceSource {
    val preferred = MarketPriceSource.fromOptionalRaw(preferredPriceSource)
    val desired = preferred ?: globalSource
    val hasCmId = (cardmarketProductId ?: 0L) > 0L
    val hasTcgId = (tcgplayerProductId ?: 0L) > 0L
    val cmPrice = effectiveMarketPriceEur(variant, priceType)
    val tcgPrice = effectiveTcgplayerPriceUsd(variant, priceType)
    return when (desired) {
        MarketPriceSource.CARDMARKET -> when {
            cmPrice != null -> MarketPriceSource.CARDMARKET
            !hasCmId && (tcgPrice != null || hasTcgId) -> MarketPriceSource.TCGPLAYER
            tcgPrice != null -> MarketPriceSource.TCGPLAYER
            else -> MarketPriceSource.CARDMARKET
        }
        MarketPriceSource.TCGPLAYER -> when {
            tcgPrice != null -> MarketPriceSource.TCGPLAYER
            !hasTcgId && (cmPrice != null || hasCmId) -> MarketPriceSource.CARDMARKET
            hasTcgId -> MarketPriceSource.TCGPLAYER
            cmPrice != null -> MarketPriceSource.CARDMARKET
            else -> MarketPriceSource.TCGPLAYER
        }
    }
}

fun CardCatalogEntity.effectiveUnitPricePln(
    variant: CardVariant = CardVariant.NORMAL,
    eurPlnRate: Double = 4.30,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    usdPlnRate: Double = 4.10,
    priceSource: MarketPriceSource = MarketPriceSource.CARDMARKET
): Double? {
    manualPricePln?.takeIf { it > 0.0 }?.let { return it }
    val activeSource = resolveEffectivePriceSource(priceSource, variant, priceType)
    return when (activeSource) {
        MarketPriceSource.CARDMARKET -> {
            effectiveMarketPriceEur(variant, priceType)?.times(eurPlnRate)
                ?: effectiveTcgplayerPriceUsd(variant, priceType)?.times(usdPlnRate)
        }
        MarketPriceSource.TCGPLAYER -> {
            effectiveTcgplayerPriceUsd(variant, priceType)?.times(usdPlnRate)
                ?: effectiveMarketPriceEur(variant, priceType)?.times(eurPlnRate)
        }
    }
}

/**
 * Returns the card's own price if available (manual, Cardmarket, or TCGplayer); otherwise falls back to
 * the base print variant (or any other sibling print variant in the same card number group)
 * that has a known price.
 */
fun CardCatalogEntity.effectiveUnitPricePlnWithFallback(
    variant: CardVariant = CardVariant.NORMAL,
    eurPlnRate: Double = 4.30,
    siblingVariants: List<CardCatalogEntity> = emptyList(),
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    usdPlnRate: Double = 4.10,
    priceSource: MarketPriceSource = MarketPriceSource.CARDMARKET
): Pair<Double?, Boolean> {
    effectiveUnitPricePln(variant, eurPlnRate, priceType, usdPlnRate, priceSource)?.let { return it to false }
    val orderedSiblings = siblingVariants
        .filter { it.cardId != cardId }
        .sortedPrintVariants()
    for (sibling in orderedSiblings) {
        val siblingPrice = sibling.effectiveUnitPricePln(variant, eurPlnRate, priceType, usdPlnRate, priceSource)
            ?: sibling.effectiveUnitPricePln(CardVariant.NORMAL, eurPlnRate, priceType, usdPlnRate, priceSource)
        if (siblingPrice != null && siblingPrice > 0.0) {
            return siblingPrice to true
        }
    }
    return null to false
}

fun CardCatalogEntity.hasManualPriceOverride(): Boolean = (manualPricePln ?: 0.0) > 0.0

fun SealedProductEntity.effectiveMarketPriceEur(
    priceType: CardmarketPriceType = CardmarketPriceType.AVG
): Double? = when (priceType) {
    CardmarketPriceType.AVG ->
        avg7Eur?.takeIf { it > 0.0 } ?: trendEur?.takeIf { it > 0.0 } ?: lowEur?.takeIf { it > 0.0 }
    CardmarketPriceType.LOW ->
        lowEur?.takeIf { it > 0.0 } ?: trendEur?.takeIf { it > 0.0 } ?: avg7Eur?.takeIf { it > 0.0 }
}

fun SealedProductEntity.effectiveTcgplayerPriceUsd(
    priceType: CardmarketPriceType = CardmarketPriceType.AVG
): Double? = when (priceType) {
    CardmarketPriceType.AVG ->
        tcgMarketUsd?.takeIf { it > 0.0 } ?: tcgLowUsd?.takeIf { it > 0.0 }
    CardmarketPriceType.LOW ->
        tcgLowUsd?.takeIf { it > 0.0 } ?: tcgMarketUsd?.takeIf { it > 0.0 }
}

fun SealedProductEntity.resolveEffectivePriceSource(
    globalSource: MarketPriceSource = MarketPriceSource.CARDMARKET,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG
): MarketPriceSource {
    val preferred = MarketPriceSource.fromOptionalRaw(preferredPriceSource)
    val desired = preferred ?: globalSource
    val hasCmId = (cardmarketProductId ?: 0L) > 0L
    val hasTcgId = (tcgplayerProductId ?: 0L) > 0L
    val cmPrice = effectiveMarketPriceEur(priceType)
    val tcgPrice = effectiveTcgplayerPriceUsd(priceType)
    return when (desired) {
        MarketPriceSource.CARDMARKET -> when {
            cmPrice != null -> MarketPriceSource.CARDMARKET
            !hasCmId && (tcgPrice != null || hasTcgId) -> MarketPriceSource.TCGPLAYER
            tcgPrice != null -> MarketPriceSource.TCGPLAYER
            else -> MarketPriceSource.CARDMARKET
        }
        MarketPriceSource.TCGPLAYER -> when {
            tcgPrice != null -> MarketPriceSource.TCGPLAYER
            !hasTcgId && (cmPrice != null || hasCmId) -> MarketPriceSource.CARDMARKET
            hasTcgId -> MarketPriceSource.TCGPLAYER
            cmPrice != null -> MarketPriceSource.CARDMARKET
            else -> MarketPriceSource.TCGPLAYER
        }
    }
}

fun SealedProductEntity.effectiveUnitPricePln(
    eurPlnRate: Double = 4.30,
    priceType: CardmarketPriceType = CardmarketPriceType.AVG,
    usdPlnRate: Double = 4.10,
    priceSource: MarketPriceSource = MarketPriceSource.CARDMARKET
): Double? {
    manualPricePln?.takeIf { it > 0.0 }?.let { return it }
    val activeSource = resolveEffectivePriceSource(priceSource, priceType)
    return when (activeSource) {
        MarketPriceSource.CARDMARKET -> {
            effectiveMarketPriceEur(priceType)?.times(eurPlnRate)
                ?: effectiveTcgplayerPriceUsd(priceType)?.times(usdPlnRate)
        }
        MarketPriceSource.TCGPLAYER -> {
            effectiveTcgplayerPriceUsd(priceType)?.times(usdPlnRate)
                ?: effectiveMarketPriceEur(priceType)?.times(eurPlnRate)
        }
    }
}

fun SealedProductEntity.hasManualPriceOverride(): Boolean = (manualPricePln ?: 0.0) > 0.0

data class OcrMatchCandidate(
    val card: CardCatalogEntity,
    val detectedNumber: String?,
    val detectedName: String?,
    val confidenceFrames: Int
)

data class ScoredOcrCandidate(
    val card: CardCatalogEntity,
    val score: Int,
    val nameSimilarity: Double = 0.0,
    val visualSimilarity: Double = 0.0,
    val numberMatched: Boolean = false,
    val setMatched: Boolean = false,
    val matchReason: String = ""
)

sealed interface OcrMatchResolution {
    data class Confident(val candidate: ScoredOcrCandidate) : OcrMatchResolution
    data class Ambiguous(
        val candidates: List<ScoredOcrCandidate>,
        val reason: String
    ) : OcrMatchResolution
    data object FilteredBasicEnergy : OcrMatchResolution
    data object NoMatch : OcrMatchResolution
}

private val BASIC_ENERGY_ELEMENT_NAMES = setOf(
    "grass",
    "fire",
    "water",
    "lightning",
    "electric",
    "psychic",
    "fighting",
    "darkness",
    "dark",
    "metal",
    "steel",
    "fairy"
)

private val COLLECTIBLE_ENERGY_RARITY_TOKENS = listOf(
    "hyper",
    "secret",
    "ultra",
    "special illustration",
    "illustration rare",
    "gold",
    "textured",
    "ur",
    "sr",
    "sar"
)

fun CardCatalogEntity.isBasicEnergy(): Boolean {
    val normalizedRarity = rarity.trim().lowercase()
    if (normalizedRarity == "basic energy") return true
    // Keep numbered Secret / Hyper / Gold / Textured collectible basic energy cards scannable!
    if (COLLECTIBLE_ENERGY_RARITY_TOKENS.any { normalizedRarity.contains(it) }) {
        return false
    }
    val localInt = localId.trim().filter { it.isDigit() }.toIntOrNull()
    if (setCardCount > 15 && localInt != null && localInt > setCardCount) {
        return false
    }

    val normalizedName = name.trim().lowercase()
        .replace(WHITESPACE_COLLAPSE_REGEX, " ")
    if (normalizedName.startsWith("basic ") && normalizedName.contains("energy")) {
        return true
    }

    val compactName = normalizedName.replace(" ", "")
    if (compactName.startsWith("基本") && compactName.endsWith("エネルギー")) {
        return true
    }

    if (category.equals("Energy", ignoreCase = true)) {
        return BASIC_ENERGY_ELEMENT_NAMES.any { element ->
            normalizedName == "$element energy" || normalizedName == "basic $element energy"
        }
    }

    return false
}

fun CardCatalogEntity.availableVariants(): List<CardVariant> {
    val list = mutableListOf<CardVariant>()
    if (hasNormal) list.add(CardVariant.NORMAL)
    if (hasHolo) list.add(CardVariant.HOLO)
    if (hasReverse) list.add(CardVariant.REVERSE_HOLO)
    if (hasFirstEdition) list.add(CardVariant.FIRST_EDITION)
    if (list.isEmpty()) list.add(CardVariant.NORMAL)
    return list
}

fun SetEntity.iconUrl(): String? {
    val raw = symbolUrl?.takeIf { it.isNotBlank() }
        ?: logoUrl?.takeIf { it.isNotBlank() }
        ?: return null
    return if (raw.endsWith(".webp") || raw.endsWith(".png") || raw.endsWith(".jpg") || raw.endsWith(".jpeg")) {
        raw
    } else {
        "$raw.webp"
    }
}

fun SetEntity.logoImageUrl(): String? {
    val raw = logoUrl?.takeIf { it.isNotBlank() } ?: return null
    return if (raw.endsWith(".webp") || raw.endsWith(".png") || raw.endsWith(".jpg") || raw.endsWith(".jpeg")) {
        raw
    } else {
        "$raw.webp"
    }
}

fun SetEntity.symbolImageUrl(): String? {
    val raw = symbolUrl?.takeIf { it.isNotBlank() } ?: return null
    return if (raw.endsWith(".webp") || raw.endsWith(".png") || raw.endsWith(".jpg") || raw.endsWith(".jpeg")) {
        raw
    } else {
        "$raw.webp"
    }
}

fun CardCatalogEntity.thumbnailImageUrl(): String? =
    imageUrl?.takeIf { it.isNotBlank() }?.let { base ->
        if (base.endsWith(".webp") || base.endsWith(".png") || base.endsWith(".jpg") || base.endsWith(".jpeg")) base
        else "$base/low.webp"
    }

fun CardCatalogEntity.highResImageUrl(): String? =
    imageUrl?.takeIf { it.isNotBlank() }?.let { base ->
        if (base.endsWith(".webp") || base.endsWith(".png") || base.endsWith(".jpg") || base.endsWith(".jpeg")) base
        else "$base/high.webp"
    }

fun CardCatalogEntity.isPromoCard(): Boolean {
    val idLower = setId.lowercase()
    val nameLower = setName.lowercase()
    val rarityLower = rarity.lowercase()
    return rarityLower.contains("promo") ||
        nameLower.contains("promo") ||
        idLower.endsWith("p") ||
        idLower == "p-a"
}

/**
 * Preserves the exact rarity string written in the database (e.g. "Black Star Promo", "Promo").
 */
fun CardCatalogEntity.normalizedRarityBucket(): String {
    val r = rarity.trim()
    val lower = r.lowercase()
    return if (r.isEmpty() || lower == "unknown" || lower == "none") {
        "Other"
    } else {
        r
    }
}

fun defaultRarityPriority(bucket: String): Int = when (bucket.trim().lowercase()) {
    "mega hyper rare", "mur" -> 0
    "hyper rare", "ur", "secret rare", "crown" -> 1
    "mega attack rare", "ma", "bwr", "black white rare", "fur" -> 2
    "special illustration rare", "sar" -> 3
    "shiny ultra rare", "ssr" -> 4
    "ultra rare", "sr", "full art trainer" -> 5
    "illustration rare", "ar" -> 6
    "shiny rare", "shiny rare v", "shiny rare vmax", "s" -> 7
    "ace spec rare", "ace" -> 8
    "promo", "black star promo", "black star promos" -> 9
    "classic collection", "classic" -> 10
    "pikachu rare", "pikachurare" -> 11
    "double rare", "rr", "holo rare v", "holo rare vmax", "holo rare vstar" -> 13
    "rare", "r", "holo rare", "rare holo" -> 14
    "uncommon", "u" -> 15
    "common", "c" -> 16
    else -> 12
}

fun rarityDisplayPriority(bucket: String, customOrder: List<String> = emptyList()): Int {
    if (customOrder.isNotEmpty()) {
        val idx = customOrder.indexOfFirst { it.equals(bucket.trim(), ignoreCase = true) }
        if (idx >= 0) return idx
        return customOrder.size + defaultRarityPriority(bucket)
    }
    return defaultRarityPriority(bucket)
}

fun isSpecialRarityBucket(bucket: String): Boolean = defaultRarityPriority(bucket) <= 11

object PhysicalSetFilter {
    private val digitalSeriesRegex = Regex("""^(tcgp|tcgl|live)$""", RegexOption.IGNORE_CASE)
    private val pocketSetIdRegexA = Regex("""^A\d+[a-z]?$""", RegexOption.IGNORE_CASE)
    private val pocketSetIdRegexB = Regex("""^B\d+[a-z]?$""", RegexOption.IGNORE_CASE)
    private val pocketPromoIdRegex = Regex("""^P-[A-Z]$""", RegexOption.IGNORE_CASE)
    private val digitalAssetPathRegex = Regex("""/(tcgp|tcgl|live)/""", RegexOption.IGNORE_CASE)

    fun isDigitalOnlySet(
        setId: String,
        setName: String? = null,
        serieId: String? = null,
        serieName: String? = null,
        logoUrl: String? = null,
        symbolUrl: String? = null
    ): Boolean {
        val cleanId = setId.trim()
        val idLower = cleanId.lowercase()
        val serieIdLower = serieId?.trim()?.lowercase().orEmpty()
        val serieNameLower = serieName?.trim()?.lowercase().orEmpty()
        val nameLower = setName?.trim()?.lowercase().orEmpty()

        if (serieIdLower.isNotEmpty() && (
                digitalSeriesRegex.matches(serieIdLower) ||
                    serieIdLower.contains("tcgp") ||
                    serieIdLower.contains("tcgl") ||
                    serieIdLower.contains("live")
                )
        ) {
            return true
        }

        if (serieNameLower.contains("tcg pocket") || serieNameLower.contains("tcg live")) {
            return true
        }

        if (cleanId.isNotEmpty() && (
                pocketSetIdRegexA.matches(cleanId) ||
                    pocketSetIdRegexB.matches(cleanId) ||
                    pocketPromoIdRegex.matches(cleanId) ||
                    idLower.contains("tcgp") ||
                    idLower.contains("tcgl") ||
                    idLower.contains("live")
                )
        ) {
            return true
        }

        if (nameLower.contains("tcg pocket") ||
            nameLower.contains("tcg live") ||
            nameLower == "promo-a" ||
            nameLower == "promo-b"
        ) {
            return true
        }

        if ((!logoUrl.isNullOrBlank() && digitalAssetPathRegex.containsMatchIn(logoUrl)) ||
            (!symbolUrl.isNullOrBlank() && digitalAssetPathRegex.containsMatchIn(symbolUrl))
        ) {
            return true
        }

        return false
    }

    fun isPhysicalSet(
        setId: String,
        setName: String? = null,
        serieId: String? = null,
        serieName: String? = null,
        logoUrl: String? = null,
        symbolUrl: String? = null
    ): Boolean = !isDigitalOnlySet(
        setId = setId,
        setName = setName,
        serieId = serieId,
        serieName = serieName,
        logoUrl = logoUrl,
        symbolUrl = symbolUrl
    )

    fun isPhysicalSet(set: SetEntity): Boolean = isPhysicalSet(
        setId = set.effectiveApiSetId(),
        setName = set.name,
        logoUrl = set.logoUrl,
        symbolUrl = set.symbolUrl
    )
}
