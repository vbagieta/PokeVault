package com.example.ui.util

import com.example.data.local.CardCatalogEntity
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.rarityDisplayPriority

data class LocalIdSortKey(
    val prefixBucket: Int,
    val prefix: String,
    val numericPart: Int,
    val suffix: String,
    val raw: String
)

object CardSortUtils {
    private val localIdRegex = Regex("""^([A-Z]*)(\d+)(.*)$""")

    fun parseLocalIdSortKey(localId: String): LocalIdSortKey {
        val clean = localId.trim().uppercase()
        val match = localIdRegex.find(clean)
        return if (match != null) {
            val prefix = match.groupValues[1]
            val number = match.groupValues[2].toIntOrNull() ?: Int.MAX_VALUE
            val suffix = match.groupValues[3]
            LocalIdSortKey(
                prefixBucket = if (prefix.isEmpty()) 0 else 1,
                prefix = prefix,
                numericPart = number,
                suffix = suffix,
                raw = clean
            )
        } else {
            LocalIdSortKey(
                prefixBucket = 2,
                prefix = clean,
                numericPart = Int.MAX_VALUE,
                suffix = "",
                raw = clean
            )
        }
    }

    fun compareByNumber(a: CardCatalogEntity, b: CardCatalogEntity): Int {
        val ka = parseLocalIdSortKey(a.localId)
        val kb = parseLocalIdSortKey(b.localId)
        return compareValuesBy(
            ka,
            kb,
            { it.prefixBucket },
            { it.prefix },
            { it.numericPart },
            { it.suffix },
            { it.raw }
        )
    }

    fun rarityRank(card: CardCatalogEntity): Int {
        val bucket = card.normalizedRarityBucket()
        if (bucket.equals("Unknown", ignoreCase = true) || bucket.equals("Other", ignoreCase = true)) {
            return Int.MAX_VALUE
        }
        return rarityDisplayPriority(bucket)
    }

    fun compareByRarityDesc(a: CardCatalogEntity, b: CardCatalogEntity): Int {
        val ra = rarityRank(a)
        val rb = rarityRank(b)
        return if (ra != rb) ra.compareTo(rb) else compareByNumber(a, b)
    }

    fun compareByRarityAsc(a: CardCatalogEntity, b: CardCatalogEntity): Int {
        val ra = rarityRank(a)
        val rb = rarityRank(b)
        if (ra == Int.MAX_VALUE && rb == Int.MAX_VALUE) return compareByNumber(a, b)
        if (ra == Int.MAX_VALUE) return 1
        if (rb == Int.MAX_VALUE) return -1
        val cmp = rb.compareTo(ra)
        return if (cmp != 0) cmp else compareByNumber(a, b)
    }

    fun comparePositivePricesAsc(
        priceA: Double,
        priceB: Double,
        cardA: CardCatalogEntity,
        cardB: CardCatalogEntity
    ): Int {
        val hasA = priceA > 0.0
        val hasB = priceB > 0.0
        return when {
            !hasA && !hasB -> compareByNumber(cardA, cardB)
            !hasA -> 1
            !hasB -> -1
            else -> {
                val cmp = priceA.compareTo(priceB)
                if (cmp != 0) cmp else compareByNumber(cardA, cardB)
            }
        }
    }

    fun comparePositivePricesDesc(
        priceA: Double,
        priceB: Double,
        cardA: CardCatalogEntity,
        cardB: CardCatalogEntity
    ): Int {
        val hasA = priceA > 0.0
        val hasB = priceB > 0.0
        return when {
            !hasA && !hasB -> compareByNumber(cardA, cardB)
            !hasA -> 1
            !hasB -> -1
            else -> {
                val cmp = priceB.compareTo(priceA)
                if (cmp != 0) cmp else compareByNumber(cardA, cardB)
            }
        }
    }
}
