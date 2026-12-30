package com.example

import com.example.data.local.CardCatalogEntity
import com.example.data.local.SealedProductEntity
import com.example.data.remote.CollectrMatchDecision
import com.example.data.remote.CollectrScrapedProduct
import com.example.data.remote.CollectrStrictMatcher
import com.example.domain.model.CardCondition
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.ItemPriceTrend
import com.example.domain.model.MarketPriceSource
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.resolveEffectivePriceSource
import com.example.ui.util.CardSortUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V320FeatureUnitTest {

    private fun sampleCard(
        cardId: String,
        name: String = "Pikachu",
        setId: String = "sv01",
        setName: String = "Scarlet & Violet",
        localId: String = "001",
        displayNumber: String = "001/198",
        language: String = "en",
        cmId: Long? = 1001L,
        tcgId: Long? = 5001L,
        avgEur: Double? = 10.0,
        lowEur: Double? = 8.0,
        tcgMarketUsd: Double? = 12.0,
        tcgLowUsd: Double? = 9.0,
        preferredSource: String? = null
    ) = CardCatalogEntity(
        cardId = cardId,
        setId = setId,
        setName = setName,
        localId = localId,
        setCardCount = 198,
        displayNumber = displayNumber,
        name = name,
        rarity = "Illustration Rare",
        language = language,
        imageUrl = null,
        cardmarketProductId = cmId,
        trendEur = avgEur,
        avg7Eur = avgEur,
        lowEur = lowEur,
        tcgplayerProductId = tcgId,
        tcgMarketUsd = tcgMarketUsd,
        tcgLowUsd = tcgLowUsd,
        preferredPriceSource = preferredSource
    )

    private fun sampleSealed(
        sealedId: String,
        name: String = "Booster Box",
        setId: String = "sv01",
        setName: String = "Scarlet & Violet",
        cmId: Long? = null,
        tcgId: Long? = 7001L,
        avgEur: Double? = null,
        tcgMarketUsd: Double? = 120.0,
        tcgLowUsd: Double? = 110.0,
        preferredSource: String? = null
    ) = SealedProductEntity(
        sealedId = sealedId,
        setId = setId,
        setName = setName,
        setCode = "SV01",
        name = name,
        language = "en",
        imageUrl = null,
        cardmarketProductId = cmId,
        trendEur = avgEur,
        avg7Eur = avgEur,
        tcgplayerProductId = tcgId,
        tcgMarketUsd = tcgMarketUsd,
        tcgLowUsd = tcgLowUsd,
        preferredPriceSource = preferredSource
    )

    @Test
    fun trendSortDescAndAsc_followExactGainNeutralLossOrder() {
        val items = listOf(
            "loss_big" to ItemPriceTrend(deltaPln = -50.0, deltaPercent = -25.0),
            "neutral_zero" to ItemPriceTrend(deltaPln = 0.0, deltaPercent = 0.0),
            "gain_small" to ItemPriceTrend(deltaPln = 5.0, deltaPercent = 4.0),
            "loss_small" to ItemPriceTrend(deltaPln = -2.0, deltaPercent = -3.0),
            "neutral_null" to null,
            "gain_big" to ItemPriceTrend(deltaPln = 40.0, deltaPercent = 30.0)
        )

        val descOrder = items.sortedWith { a, b ->
            CardSortUtils.compareByTrendDesc(a.second, b.second) { a.first.compareTo(b.first) }
        }.map { it.first }

        assertEquals(
            listOf("gain_big", "gain_small", "neutral_null", "neutral_zero", "loss_small", "loss_big"),
            descOrder
        )

        val ascOrder = items.sortedWith { a, b ->
            CardSortUtils.compareByTrendAsc(a.second, b.second) { a.first.compareTo(b.first) }
        }.map { it.first }

        assertEquals(
            listOf("loss_big", "loss_small", "neutral_null", "neutral_zero", "gain_small", "gain_big"),
            ascOrder
        )
    }

    @Test
    fun pricing_usesTcgplayerFallbackWhenNoCardmarketId_andHonorsPerItemOverride() {
        val sealedNoCm = sampleSealed(
            sealedId = "s1",
            cmId = null,
            avgEur = null,
            tcgId = 7001L,
            tcgMarketUsd = 100.0
        )
        assertEquals(
            MarketPriceSource.TCGPLAYER,
            sealedNoCm.resolveEffectivePriceSource(MarketPriceSource.CARDMARKET, CardmarketPriceType.AVG)
        )
        val fallbackPln = sealedNoCm.effectiveUnitPricePln(
            eurPlnRate = 4.25,
            priceType = CardmarketPriceType.AVG,
            usdPlnRate = 4.00,
            priceSource = MarketPriceSource.CARDMARKET
        )
        assertEquals(400.0, fallbackPln!!, 0.001)

        val cardWithOverride = sampleCard(
            cardId = "c1",
            cmId = 1001L,
            avgEur = 10.0,
            tcgId = 5001L,
            tcgMarketUsd = 20.0,
            preferredSource = MarketPriceSource.TCGPLAYER.name
        )
        assertEquals(
            MarketPriceSource.TCGPLAYER,
            cardWithOverride.resolveEffectivePriceSource(MarketPriceSource.CARDMARKET, CardVariant.NORMAL, CardmarketPriceType.AVG)
        )
        val overridePln = cardWithOverride.effectiveUnitPricePln(
            variant = CardVariant.NORMAL,
            eurPlnRate = 4.25,
            priceType = CardmarketPriceType.AVG,
            usdPlnRate = 4.00,
            priceSource = MarketPriceSource.CARDMARKET
        )
        assertEquals(80.0, overridePln!!, 0.001)
    }

    @Test
    fun collectrUrlNormalization_handlesUuidHandleAndRejectsInvalid() {
        assertEquals(
            "https://app.getcollectr.com/showcase/profile/af257bf9-3d0d-43ac-9dcd-605acd1d0cae",
            CollectrStrictMatcher.normalizeShowcaseUrl("https://app.getcollectr.com/showcase/profile/af257bf9-3d0d-43ac-9dcd-605acd1d0cae?tab=all")
        )
        assertEquals(
            "https://app.getcollectr.com/showcase/profile/@vbagieta",
            CollectrStrictMatcher.normalizeShowcaseUrl("@vbagieta")
        )
        assertNull(CollectrStrictMatcher.normalizeShowcaseUrl("https://example.com/not-collectr"))
    }

    @Test
    fun collectrStrictMatcher_importsOnlyExactMatchesAndSkipsGradedOrMissing() {
        val card = sampleCard(cardId = "sv01-001", tcgId = 665900L, name = "Mega Lucario ex")
        val sealed = sampleSealed(sealedId = "sv01-bb", tcgId = 777001L, name = "Booster Box")

        val scraped = listOf(
            CollectrScrapedProduct(
                uniqueKey = "k1",
                productId = 665900L,
                categoryName = "Pokemon",
                groupName = "Scarlet & Violet",
                productName = "Mega Lucario ex",
                cardNumber = "001/198",
                rarity = "Illustration Rare",
                quantity = 2,
                isCard = true,
                condition = "Near Mint",
                subType = "Holofoil",
                gradeCompany = null,
                isOwned = true,
                isWatchlist = false
            ),
            CollectrScrapedProduct(
                uniqueKey = "k2",
                productId = 777001L,
                categoryName = "Pokemon",
                groupName = "Scarlet & Violet",
                productName = "Booster Box",
                cardNumber = "",
                rarity = "",
                quantity = 1,
                isCard = false,
                condition = "Near Mint",
                subType = "",
                gradeCompany = null,
                isOwned = true,
                isWatchlist = false
            ),
            CollectrScrapedProduct(
                uniqueKey = "k3",
                productId = 665900L,
                categoryName = "Pokemon",
                groupName = "Scarlet & Violet",
                productName = "Mega Lucario ex PSA 10",
                cardNumber = "001/198",
                rarity = "Illustration Rare",
                quantity = 1,
                isCard = true,
                condition = "Near Mint",
                subType = "Holofoil",
                gradeCompany = "PSA",
                isOwned = true,
                isWatchlist = false
            ),
            CollectrScrapedProduct(
                uniqueKey = "k4",
                productId = 999999L,
                categoryName = "Pokemon",
                groupName = "Unknown Set",
                productName = "Missing Card",
                cardNumber = "099/100",
                rarity = "Rare",
                quantity = 1,
                isCard = true,
                condition = "Near Mint",
                subType = "Normal",
                gradeCompany = null,
                isOwned = true,
                isWatchlist = false
            )
        )

        val results = CollectrStrictMatcher.matchAll(scraped, listOf(card), listOf(sealed))
        assertEquals(4, results.size)

        val first = results[0] as CollectrMatchDecision.MatchedCard
        assertEquals("sv01-001", first.card.cardId)
        assertEquals(CardCondition.NM, first.condition)
        assertEquals(2, first.quantity)

        val second = results[1] as CollectrMatchDecision.MatchedSealed
        assertEquals("sv01-bb", second.sealed.sealedId)
        assertEquals(1, second.quantity)

        assertTrue(results[2] is CollectrMatchDecision.Skipped)
        assertTrue((results[2] as CollectrMatchDecision.Skipped).reason.contains("PSA"))

        assertTrue(results[3] is CollectrMatchDecision.CreateCustomCard)
    }

    @Test
    fun collectrStrictMatcher_neverCrossMatchesDifferentLanguages() {
        val enCard = sampleCard(cardId = "sv01-001", tcgId = 665900L, name = "Pikachu", language = "en")
        val jpCard = sampleCard(cardId = "ja:sv01-001", tcgId = 665900L, name = "Pikachu", language = "ja")

        val jpScraped = CollectrScrapedProduct(
            uniqueKey = "jp1",
            productId = 665900L,
            categoryName = "Pokemon",
            groupName = "Scarlet & Violet",
            productName = "Pikachu (JP)",
            cardNumber = "001/198",
            rarity = "Illustration Rare",
            quantity = 1,
            isCard = true,
            condition = "NM",
            subType = "Holofoil",
            gradeCompany = null,
            isOwned = true,
            isWatchlist = true,
            webSlugCategory = "85"
        )
        val cnScraped = jpScraped.copy(
            uniqueKey = "cn1",
            productName = "Umbreon EX (CN)",
            webSlugCategory = "3"
        )

        // With only EN card in catalog, JP/CN items must NOT cross-match EN card (they become custom cards instead)
        val onlyEnRes = CollectrStrictMatcher.matchAll(listOf(jpScraped, cnScraped), listOf(enCard), emptyList())
        assertTrue(onlyEnRes[0] is CollectrMatchDecision.CreateCustomCard)
        assertEquals("ja", (onlyEnRes[0] as CollectrMatchDecision.CreateCustomCard).language)
        assertTrue(onlyEnRes[1] is CollectrMatchDecision.CreateCustomCard)
        assertEquals("zh", (onlyEnRes[1] as CollectrMatchDecision.CreateCustomCard).language)

        // With both EN and JP cards in catalog, JP item matches ONLY JP card (even when watchlist = true)
        val bothRes = CollectrStrictMatcher.matchAll(listOf(jpScraped), listOf(enCard, jpCard), emptyList())
        val matched = bothRes[0] as CollectrMatchDecision.MatchedCard
        assertEquals("ja:sv01-001", matched.card.cardId)
    }

    @Test
    fun cardmarketHistoryClient_parsesGzipDayJsonStream() {
        val sampleJson = """
            {
              "date": "2026-12-30",
              "currency": "EUR",
              "fields": ["avg", "avg7", "avg30", "avg-holo"],
              "count": 2,
              "prices": {
                "273532": [0.12, 0.09, 0.14, 1.0],
                "999999": [5.0, 4.5, 4.0, null]
              }
            }
        """.trimIndent()
        val parsed = com.example.data.remote.CardmarketHistoryClient.parseDayJsonStream(
            fallbackDate = "2026-12-30",
            inputStream = sampleJson.byteInputStream(Charsets.UTF_8),
            targetProductIds = setOf(273532L)
        )
        assertEquals("2026-12-30", parsed.date)
        assertEquals(1, parsed.pricesByProductId.size)
        val entry = parsed.pricesByProductId[273532L]!!
        assertEquals(0.12, entry.avgEur!!, 0.0001)
        assertEquals(1.0, entry.avgHoloEur!!, 0.0001)
    }
}
