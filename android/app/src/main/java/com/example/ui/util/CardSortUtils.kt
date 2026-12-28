package com.example.ui.util

import com.example.data.local.CardCatalogEntity
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.ItemPriceTrend
import com.example.domain.model.effectiveUnitPricePlnWithFallback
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

    fun rarityRank(card: CardCatalogEntity, customOrder: List<String> = emptyList()): Int {
        val bucket = card.normalizedRarityBucket()
        if (bucket.equals("Unknown", ignoreCase = true) || bucket.equals("Other", ignoreCase = true)) {
            return Int.MAX_VALUE
        }
        return rarityDisplayPriority(bucket, customOrder)
    }

    fun compareByRarityDesc(
        a: CardCatalogEntity,
        b: CardCatalogEntity,
        customOrder: List<String> = emptyList()
    ): Int {
        val ra = rarityRank(a, customOrder)
        val rb = rarityRank(b, customOrder)
        return if (ra != rb) ra.compareTo(rb) else compareByNumber(a, b)
    }

    fun compareByRarityAsc(
        a: CardCatalogEntity,
        b: CardCatalogEntity,
        customOrder: List<String> = emptyList()
    ): Int {
        val ra = rarityRank(a, customOrder)
        val rb = rarityRank(b, customOrder)
        if (ra == Int.MAX_VALUE && rb == Int.MAX_VALUE) return compareByNumber(a, b)
        if (ra == Int.MAX_VALUE) return 1
        if (rb == Int.MAX_VALUE) return -1
        val cmp = rb.compareTo(ra)
        return if (cmp != 0) cmp else compareByNumber(a, b)
    }

    fun compareByPriceDesc(
        a: CardCatalogEntity,
        b: CardCatalogEntity,
        eurPlnRate: Double,
        aSiblings: List<CardCatalogEntity> = emptyList(),
        bSiblings: List<CardCatalogEntity> = emptyList(),
        priceType: CardmarketPriceType = CardmarketPriceType.AVG
    ): Int {
        val pa = a.effectiveUnitPricePlnWithFallback(CardVariant.NORMAL, eurPlnRate, aSiblings, priceType).first?.takeIf { it > 0.0 }
        val pb = b.effectiveUnitPricePlnWithFallback(CardVariant.NORMAL, eurPlnRate, bSiblings, priceType).first?.takeIf { it > 0.0 }
        if (pa == null && pb == null) return compareByNumber(a, b)
        if (pa == null) return 1
        if (pb == null) return -1
        val cmp = pb.compareTo(pa)
        return if (cmp != 0) cmp else compareByNumber(a, b)
    }

    fun compareByPriceAsc(
        a: CardCatalogEntity,
        b: CardCatalogEntity,
        eurPlnRate: Double,
        aSiblings: List<CardCatalogEntity> = emptyList(),
        bSiblings: List<CardCatalogEntity> = emptyList(),
        priceType: CardmarketPriceType = CardmarketPriceType.AVG
    ): Int {
        val pa = a.effectiveUnitPricePlnWithFallback(CardVariant.NORMAL, eurPlnRate, aSiblings, priceType).first?.takeIf { it > 0.0 }
        val pb = b.effectiveUnitPricePlnWithFallback(CardVariant.NORMAL, eurPlnRate, bSiblings, priceType).first?.takeIf { it > 0.0 }
        if (pa == null && pb == null) return compareByNumber(a, b)
        if (pa == null) return 1
        if (pb == null) return -1
        val cmp = pa.compareTo(pb)
        return if (cmp != 0) cmp else compareByNumber(a, b)
    }

    fun compareByTrendDesc(
        aTrend: ItemPriceTrend?,
        bTrend: ItemPriceTrend?,
        fallback: () -> Int = { 0 }
    ): Int {
        if (aTrend == null && bTrend == null) return fallback()
        if (aTrend == null) return 1
        if (bTrend == null) return -1
        val cmpPct = bTrend.deltaPercent.compareTo(aTrend.deltaPercent)
        if (cmpPct != 0) return cmpPct
        val cmpPln = bTrend.deltaPln.compareTo(aTrend.deltaPln)
        return if (cmpPln != 0) cmpPln else fallback()
    }

    fun compareByTrendAsc(
        aTrend: ItemPriceTrend?,
        bTrend: ItemPriceTrend?,
        fallback: () -> Int = { 0 }
    ): Int {
        if (aTrend == null && bTrend == null) return fallback()
        if (aTrend == null) return 1
        if (bTrend == null) return -1
        val cmpPct = aTrend.deltaPercent.compareTo(bTrend.deltaPercent)
        if (cmpPct != 0) return cmpPct
        val cmpPln = aTrend.deltaPln.compareTo(bTrend.deltaPln)
        return if (cmpPln != 0) cmpPln else fallback()
    }
}
