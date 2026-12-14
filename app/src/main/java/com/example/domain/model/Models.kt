package com.example.domain.model

import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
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
    D7("7d", 7),
    D30("30d", 30),
    D90("90d", 90),
    ALL("Od początku", null)
}

enum class CardLanguage(
    val labelPl: String,
    val shortBadge: String,
    val apiLanguages: List<String>
) {
    ENGLISH("Angielskie", "EN", listOf("en")),
    JAPANESE("Japońskie", "JP", listOf("ja"));

    companion object {
        fun fromApiLanguage(lang: String?): CardLanguage {
            val clean = lang?.trim()?.lowercase().orEmpty()
            return if (clean == "ja") JAPANESE else ENGLISH
        }
    }
}

fun scopedSetId(apiLang: String, rawSetId: String): String =
    if (apiLang == "en") rawSetId else "$apiLang:$rawSetId"

fun scopedCardId(apiLang: String, rawCardId: String): String =
    if (apiLang == "en") rawCardId else "$apiLang:$rawCardId"

fun inferApiLanguageFromScopedId(scopedId: String): String {
    val prefix = scopedId.substringBefore(":", "")
    return if (prefix.equals("ja", ignoreCase = true)) "ja" else "en"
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
    "ja" -> "JP"
    else -> null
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
    val rarityBreakdown: List<RarityBreakdownItem> = emptyList(),
    val finishBreakdown: List<FinishBreakdownItem> = emptyList()
)

data class ChartPoint(
    val dateKey: String,
    val displayDate: String,
    val totalCardsCount: Int
)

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

fun CardCatalogEntity.isBasicEnergy(): Boolean {
    val normalizedRarity = rarity.trim().lowercase()
    if (normalizedRarity == "basic energy") return true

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

fun rarityDisplayPriority(bucket: String): Int = when (bucket.lowercase()) {
    "special illustration rare" -> 0
    "black star promo", "black star promos", "promo" -> 1
    "hyper rare", "secret rare", "mega hyper rare", "crown", "black white rare" -> 2
    "illustration rare" -> 3
    "ultra rare", "shiny ultra rare", "full art trainer", "classic collection", "classic" -> 4
    "ace spec rare", "radiant rare", "amazing rare", "shiny rare", "shiny rare v", "shiny rare vmax",
    "mega attack rare", "legend", "rare prime", "rare holo lv.x" -> 5
    "double rare", "holo rare v", "holo rare vmax", "holo rare vstar" -> 6
    "holo rare", "rare holo", "rare" -> 7
    "uncommon" -> 8
    "common" -> 9
    else -> 10
}

fun isSpecialRarityBucket(bucket: String): Boolean = rarityDisplayPriority(bucket) <= 5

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
