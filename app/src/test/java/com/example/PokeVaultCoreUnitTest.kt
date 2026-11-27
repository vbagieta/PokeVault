package com.example

import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SetEntity
import com.example.data.local.VaultPrefsSnapshot
import com.example.data.remote.TcgdexSerieRefDto
import com.example.data.remote.TcgdexSetBriefDto
import com.example.data.repository.BackupCollectionItemDto
import com.example.data.repository.BackupManager
import com.example.data.repository.BackupPayloadDto
import com.example.data.repository.resolveOcrSearchLanguages
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.ChartRange
import com.example.domain.model.CollectionEntryDetail
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.OcrMatchResolution
import com.example.domain.model.PhysicalSetFilter
import com.example.domain.model.availableVariants
import com.example.domain.model.buildCardSearchQueryParts
import com.example.domain.model.cardLanguage
import com.example.domain.model.displaySetCode
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.iconUrl
import com.example.domain.model.inferApiLanguageFromScopedId
import com.example.domain.model.isBasicEnergy
import com.example.domain.model.isSpecialRarityBucket
import com.example.domain.model.languageBadgeLabel
import com.example.domain.model.logoImageUrl
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.priceEurForVariant
import com.example.domain.model.rarityDisplayPriority
import com.example.domain.model.scopedCardId
import com.example.domain.model.scopedSetId
import com.example.domain.model.symbolImageUrl
import com.example.domain.model.thumbnailImageUrl
import com.example.scanner.CardOcrParser
import com.example.scanner.OcrCandidateScorer
import com.example.scanner.OcrObservedLine
import com.example.scanner.OcrStabilizer
import com.example.scanner.OcrTitleScript
import com.example.scanner.ParsedOcrFrame
import com.example.ui.screens.CollectionCardsFilter
import com.example.ui.screens.CollectionCardsSort
import com.example.ui.screens.applyCollectionFilterAndSort
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PokeVaultCoreUnitTest {

    @Test
    fun ocrParser_extractsBottomLeftCardCodesWithoutDependingOnName() {
        val standardLines = listOf("111/111", "MEW EN", "Charizard ex HP 330")
        val parsedStandard = CardOcrParser.parseLines(standardLines)
        assertEquals("111/111", parsedStandard.fullNumber)
        assertEquals("111", parsedStandard.localNumber)
        assertEquals("MEW", parsedStandard.setCodeHint)
        assertEquals(111, parsedStandard.expectedSetCount)

        val promoSwsh = CardOcrParser.parse("SWSH284\nIllus. Teeziro")
        assertEquals("SWSH284", promoSwsh.fullNumber)
        assertEquals("SWSH284", promoSwsh.localNumber)
        assertEquals("SWSH", promoSwsh.setCodeHint)

        val promoSvpMultiline = CardOcrParser.parse("SVP EN\n085")
        assertEquals("SVP085", promoSvpMultiline.fullNumber)
        assertEquals("085", promoSvpMultiline.localNumber)
        assertEquals("SVP", promoSvpMultiline.setCodeHint)

        val subsetTg = CardOcrParser.parse("TG01/TG30")
        assertEquals("TG01/TG30", subsetTg.fullNumber)
        assertEquals("TG01", subsetTg.localNumber)
    }

    @Test
    fun ocrStabilizer_stabilizesOnCardCodeEvenIfOtherTextDiffers() {
        val stabilizer = OcrStabilizer(requiredConsistentFrames = 2, windowMillis = 2000L)
        val frame1 = CardOcrParser.parse("Pikachu\n025/165")
        val frame2 = CardOcrParser.parse("Random Attack 30\n025/165")

        assertNull(stabilizer.submit(frame1, 1000L))
        val stable = stabilizer.submit(frame2, 1300L)
        assertNotNull(stable)
        assertEquals(2, stable?.matchedFrames)
        assertEquals("025/165", stable?.frame?.fullNumber)
    }

    @Test
    fun variantPricing_respectsReverseHoloAvailabilityAndTrendFallback() {
        val pikachu = CardCatalogEntity(
            cardId = "sv03.5-025",
            setId = "sv03.5",
            setName = "151",
            localId = "025",
            setCardCount = 165,
            displayNumber = "025/165",
            name = "Pikachu",
            rarity = "Common",
            imageUrl = null,
            hasNormal = true,
            hasHolo = false,
            hasReverse = true,
            trendEur = 0.28,
            trendHoloEur = 1.45
        )

        val variants = pikachu.availableVariants()
        assertTrue(variants.contains(CardVariant.NORMAL))
        assertTrue(variants.contains(CardVariant.REVERSE_HOLO))
        assertFalse(variants.contains(CardVariant.HOLO))
        assertEquals(0.28, pikachu.priceEurForVariant(CardVariant.NORMAL), 0.001)
        assertEquals(1.45, pikachu.priceEurForVariant(CardVariant.REVERSE_HOLO), 0.001)
    }

    @Test
    fun backupManager_roundTripsJsonPayload() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val manager = BackupManager(moshi)
        val payload = BackupPayloadDto(
            eurPlnRate = 4.3210,
            items = listOf(
                BackupCollectionItemDto(
                    cardId = "sv03.5-025",
                    setId = "sv03.5",
                    setName = "151",
                    localId = "025",
                    setCardCount = 165,
                    displayNumber = "025/165",
                    name = "Pikachu",
                    rarity = "Common",
                    imageUrl = "https://assets.tcgdex.net/en/sv/sv03.5/025",
                    hasNormal = true,
                    hasHolo = false,
                    hasReverse = true,
                    hasFirstEdition = false,
                    trendEur = 0.28,
                    trendHoloEur = 1.45,
                    variant = CardVariant.REVERSE_HOLO.name,
                    condition = "NM",
                    quantity = 2,
                    purchasePricePln = 5.0,
                    addedAt = 1700000000000L
                )
            )
        )

        val json = manager.serialize(payload)
        val restored = manager.deserialize(json)
        assertNotNull(restored)
        assertEquals(4.3210, restored!!.eurPlnRate, 0.0001)
        assertEquals(1, restored.items.size)
        assertEquals("REVERSE_HOLO", restored.items.first().variant)
    }

    @Test
    fun promoCardWithoutImage_mapsToSpecialBlackStarPromosNearSar() {
        val galarianMoltres = CardCatalogEntity(
            cardId = "swshp-SWSH284",
            setId = "swshp",
            setName = "SWSH Black Star Promos",
            localId = "SWSH284",
            setCardCount = 307,
            displayNumber = "SWSH284",
            name = "Galarian Moltres",
            rarity = "Promo",
            imageUrl = null,
            hasNormal = false,
            hasHolo = true,
            trendEur = 8.31
        )

        assertNull(galarianMoltres.thumbnailImageUrl())
        val bucket = galarianMoltres.normalizedRarityBucket()
        assertEquals("Black Star Promos", bucket)
        assertTrue(isSpecialRarityBucket(bucket))
        assertTrue(rarityDisplayPriority(bucket) < rarityDisplayPriority("Common"))
        assertTrue(rarityDisplayPriority("Special illustration rare".let {
            galarianMoltres.copy(setId = "sv03.5", setName = "151", rarity = it).normalizedRarityBucket()
        }) <= rarityDisplayPriority(bucket))
    }

    @Test
    fun cardmarketPriceType_switchesBetweenTrendAndLowIncludingHoloFallback() {
        val card = CardCatalogEntity(
            cardId = "sv03.5-094",
            setId = "sv03.5",
            setName = "151",
            localId = "094",
            setCardCount = 165,
            displayNumber = "094/165",
            name = "Gengar",
            rarity = "Rare",
            imageUrl = null,
            hasNormal = true,
            hasHolo = true,
            hasReverse = true,
            trendEur = 1.25,
            trendHoloEur = 2.40,
            lowEur = 0.45,
            lowHoloEur = 1.10
        )

        assertEquals(1.25, card.priceEurForVariant(CardVariant.NORMAL, CardmarketPriceType.TREND), 0.001)
        assertEquals(2.40, card.priceEurForVariant(CardVariant.HOLO, CardmarketPriceType.TREND), 0.001)
        assertEquals(0.45, card.priceEurForVariant(CardVariant.NORMAL, CardmarketPriceType.LOW), 0.001)
        assertEquals(1.10, card.priceEurForVariant(CardVariant.HOLO, CardmarketPriceType.LOW), 0.001)

        val holoWithoutLowHolo = card.copy(lowHoloEur = null)
        assertEquals(0.45, holoWithoutLowHolo.priceEurForVariant(CardVariant.HOLO, CardmarketPriceType.LOW), 0.001)
    }

    @Test
    fun setEntity_iconUrlPrefersSymbolWithWebpExtension() {
        val withSymbol = SetEntity(
            setId = "sv03.5",
            name = "151",
            logoUrl = "https://assets.tcgdex.net/en/sv/sv03.5/logo",
            symbolUrl = "https://assets.tcgdex.net/univ/sv/sv03.5/symbol"
        )
        assertEquals("https://assets.tcgdex.net/univ/sv/sv03.5/symbol.webp", withSymbol.iconUrl())

        val onlyLogo = withSymbol.copy(symbolUrl = null)
        assertEquals("https://assets.tcgdex.net/en/sv/sv03.5/logo.webp", onlyLogo.iconUrl())

        val noIcon = onlyLogo.copy(logoUrl = null)
        assertNull(noIcon.iconUrl())
    }

    @Test
    fun basicEnergy_isExcludedWhileSpecialEnergyAndTrainersAreKept() {
        val basicFire = CardCatalogEntity(
            cardId = "sve-002",
            setId = "sve",
            setName = "Scarlet & Violet Energies",
            localId = "002",
            setCardCount = 8,
            displayNumber = "002/008",
            name = "Basic Fire Energy",
            rarity = "Common",
            category = "Energy",
            imageUrl = null
        )
        val wotcWater = basicFire.copy(
            cardId = "base1-102",
            setId = "base1",
            setName = "Base Set",
            localId = "102",
            name = "Water Energy"
        )
        val specialEnergy = basicFire.copy(
            cardId = "sv02-191",
            setId = "sv02",
            localId = "191",
            name = "Luminous Energy",
            rarity = "Uncommon",
            category = "Energy"
        )
        val trainerItem = basicFire.copy(
            cardId = "sv05-157",
            setId = "sv05",
            localId = "157",
            name = "Prime Catcher",
            rarity = "ACE SPEC Rare",
            category = "Trainer"
        )

        assertTrue(basicFire.isBasicEnergy())
        assertTrue(wotcWater.isBasicEnergy())
        assertFalse(specialEnergy.isBasicEnergy())
        assertFalse(trainerItem.isBasicEnergy())

        val res = OcrCandidateScorer.evaluate(
            parsed = CardOcrParser.parse("Basic Fire Energy\n002/008"),
            rawCandidates = listOf(basicFire)
        )
        assertTrue(res is OcrMatchResolution.FilteredBasicEnergy)

        val specialRes = OcrCandidateScorer.evaluate(
            parsed = CardOcrParser.parse("Luminous Energy\n191/193"),
            rawCandidates = listOf(specialEnergy.copy(setCardCount = 193, displayNumber = "191/193"))
        )
        assertTrue(specialRes is OcrMatchResolution.Confident)
    }

    @Test
    fun ocrParser_normalizesLeadingZerosSubsetCodesPromoAndNames() {
        assertEquals("4", CardOcrParser.normalizeCardCode("004"))
        assertEquals("SV1/SV198", CardOcrParser.normalizeCardCode("SV001/SV198"))
        assertEquals("TG1/TG30", CardOcrParser.normalizeCardCode("tg01 / tg30"))
        assertEquals("SWSH45", CardOcrParser.normalizeCardCode("swsh045"))

        val noisySv = CardOcrParser.parseLines(
            listOf(
                "Basic Charizard ex HP 330",
                "Illus. 5ban Graphics",
                "©2023 Pokémon 011/182 SVI EN"
            )
        )
        assertEquals("011/182", noisySv.fullNumber)
        assertEquals("11/182", noisySv.normalizedFullNumber)
        assertEquals("11", noisySv.normalizedLocalNumber)
        assertEquals(182, noisySv.expectedSetCount)
        assertEquals("SVI", noisySv.setCodeHint)
        assertTrue(noisySv.nameCandidates.any { it.contains("Charizard", ignoreCase = true) })

        val gg = CardOcrParser.parse("GG01/GG70\nHisuian Voltorb")
        assertEquals("GG01/GG70", gg.fullNumber)
        assertEquals("GG1/GG70", gg.normalizedFullNumber)
        assertNull(gg.expectedSetCount)
        assertEquals("GG70", gg.rawSetDenominator)

        val svp = CardOcrParser.parse("SVP 045")
        assertEquals("SVP045", svp.fullNumber)
        assertEquals("045", svp.localNumber)
        assertEquals("45", svp.normalizedLocalNumber)
        assertEquals("SVP", svp.setCodeHint)
    }

    @Test
    fun ocrCandidateScorer_handlesNameMismatchShortNamesAndAmbiguousTies() {
        val sv01Switch = CardCatalogEntity(
            cardId = "sv01-194",
            setId = "sv01",
            setName = "Scarlet & Violet",
            localId = "194",
            setCardCount = 198,
            displayNumber = "194/198",
            name = "Switch",
            rarity = "Common",
            category = "Trainer",
            imageUrl = null
        )
        val otherCard194 = sv01Switch.copy(
            cardId = "sv02-194",
            setId = "sv02",
            setName = "Paldea Evolved",
            setCardCount = 193,
            displayNumber = "194/193",
            name = "Boss's Orders",
            rarity = "Uncommon"
        )
        val another194 = sv01Switch.copy(
            cardId = "mew-194",
            setId = "sv03.5",
            setName = "151",
            setCardCount = 165,
            displayNumber = "194/165",
            name = "Charlzard ex", // intentionally spelled normally below
            rarity = "Ultra Rare",
            category = "Pokemon"
        ).copy(name = "Charizard ex")

        // Tie on localNumber only (no set count, no name) -> Ambiguous!
        val ambiguous = com.example.scanner.OcrCandidateScorer.evaluate(
            parsed = com.example.scanner.ParsedOcrFrame(
                localNumber = "194",
                normalizedLocalNumber = "194"
            ),
            rawCandidates = listOf(sv01Switch, otherCard194)
        )
        assertTrue(ambiguous is com.example.domain.model.OcrMatchResolution.Ambiguous)

        // With OCR typo "Charlzard ex" & localNumber 194 -> Confident picks Charizard ex
        val fuzzyWin = com.example.scanner.OcrCandidateScorer.evaluate(
            parsed = com.example.scanner.ParsedOcrFrame(
                localNumber = "194",
                normalizedLocalNumber = "194",
                nameCandidates = listOf("Charlzard ex")
            ),
            rawCandidates = listOf(sv01Switch, otherCard194, another194)
        )
        assertTrue(fuzzyWin is com.example.domain.model.OcrMatchResolution.Confident)
        assertEquals(
            "mew-194",
            (fuzzyWin as com.example.domain.model.OcrMatchResolution.Confident).candidate.card.cardId
        )

        // Exact short name "Switch" works cleanly
        val shortExact = com.example.scanner.OcrCandidateScorer.evaluate(
            parsed = com.example.scanner.ParsedOcrFrame(
                localNumber = "194",
                normalizedLocalNumber = "194",
                nameCandidates = listOf("Switch")
            ),
            rawCandidates = listOf(sv01Switch, otherCard194)
        )
        assertTrue(shortExact is com.example.domain.model.OcrMatchResolution.Confident)
        assertEquals(
            "sv01-194",
            (shortExact as com.example.domain.model.OcrMatchResolution.Confident).candidate.card.cardId
        )
    }

    @Test
    fun ocrStabilizer_mergesFramesAcrossNormalizationAndUnlocksAfterDisappearance() {
        val stabilizer = OcrStabilizer(requiredConsistentFrames = 2, windowMillis = 2000L)
        val f1 = CardOcrParser.parse("025/165")
        val f2 = CardOcrParser.parse("MEW EN\n025/165\nPikachu")

        assertNull(stabilizer.submit(f1, 1000L))
        val firstStable = stabilizer.submit(f2, 1200L)
        assertNotNull(firstStable)
        assertEquals("MEW", firstStable?.frame?.setCodeHint)
        assertTrue(firstStable?.frame?.nameCandidates?.contains("Pikachu") == true)

        // Same key inside cooldown does not refire
        assertNull(stabilizer.submit(f2, 1500L))

        // After card leaves frame (>=2 empty frames), stabilizer unlocks for rescan
        assertFalse(stabilizer.onNoCodeDetected(1600L))
        assertTrue(stabilizer.onNoCodeDetected(1700L))
        assertNull(stabilizer.submit(f1, 1800L))
        assertNotNull(stabilizer.submit(f2, 1950L))
    }

    @Test
    fun setEntity_logoAndSymbolImageUrls_appendWebpAndHandleBlank() {
        val set = SetEntity(
            setId = "sv03.5",
            name = "151",
            logoUrl = "https://assets.tcgdex.net/en/sv/sv03.5/logo",
            symbolUrl = "https://assets.tcgdex.net/univ/sv/sv03.5/symbol"
        )
        assertEquals("https://assets.tcgdex.net/en/sv/sv03.5/logo.webp", set.logoImageUrl())
        assertEquals("https://assets.tcgdex.net/univ/sv/sv03.5/symbol.webp", set.symbolImageUrl())

        val blankSet = set.copy(logoUrl = " ", symbolUrl = null)
        assertNull(blankSet.logoImageUrl())
        assertNull(blankSet.symbolImageUrl())
    }

    @Test
    fun physicalSetFilter_excludesTcgPocketAndTcgLiveWhileKeepingPhysicalSets() {
        val digitalDtos = listOf(
            TcgdexSetBriefDto(
                id = "A1",
                name = "Genetic Apex",
                logo = "https://assets.tcgdex.net/en/tcgp/A1/logo",
                serie = TcgdexSerieRefDto(id = "tcgp", name = "Pokémon TCG Pocket")
            ),
            TcgdexSetBriefDto(id = "A1a", name = "Mythical Island"),
            TcgdexSetBriefDto(id = "A2b", name = "Shining Revelry"),
            TcgdexSetBriefDto(id = "B1", name = "Mega Rising"),
            TcgdexSetBriefDto(id = "B2a", name = "Pocket Expansion B2a"),
            TcgdexSetBriefDto(id = "P-A", name = "Promo-A"),
            TcgdexSetBriefDto(id = "P-B", name = "Promo-B"),
            TcgdexSetBriefDto(id = "tcgp-special", name = "Pocket Special"),
            TcgdexSetBriefDto(id = "tcgl-starter", name = "Live Starter Deck"),
            TcgdexSetBriefDto(
                id = "custom1",
                name = "Unknown Digital",
                serie = TcgdexSerieRefDto(id = "tcgp", name = "TCG Pocket")
            ),
            TcgdexSetBriefDto(
                id = "custom2",
                name = "Asset Path Pocket",
                symbol = "https://assets.tcgdex.net/univ/tcgp/custom2/symbol"
            )
        )

        digitalDtos.forEach { dto ->
            assertFalse(
                "Expected digital set ${dto.id} (${dto.name}) to be excluded",
                PhysicalSetFilter.isPhysicalSet(
                    setId = dto.id,
                    setName = dto.name,
                    serieId = dto.serie?.id,
                    serieName = dto.serie?.name,
                    logoUrl = dto.logo,
                    symbolUrl = dto.symbol
                )
            )
        }

        val physicalDtos = listOf(
            TcgdexSetBriefDto(id = "base1", name = "Base Set", logo = "https://assets.tcgdex.net/en/base/base1/logo"),
            TcgdexSetBriefDto(id = "sv03.5", name = "151", logo = "https://assets.tcgdex.net/en/sv/sv03.5/logo"),
            TcgdexSetBriefDto(id = "sv08.5", name = "Prismatic Evolutions", logo = "https://assets.tcgdex.net/en/sv/sv08.5/logo"),
            TcgdexSetBriefDto(id = "swsh12", name = "Silver Tempest", logo = "https://assets.tcgdex.net/en/swsh/swsh12/logo"),
            TcgdexSetBriefDto(id = "swsh12.5", name = "Crown Zenith"),
            TcgdexSetBriefDto(id = "swshp", name = "SWSH Black Star Promos"),
            TcgdexSetBriefDto(id = "svp", name = "SV Black Star Promos"),
            TcgdexSetBriefDto(id = "mep", name = "Mega Evolution Black Star Promos"),
            TcgdexSetBriefDto(id = "2023sv", name = "McDonald's Collection 2023"),
            TcgdexSetBriefDto(id = "cel25", name = "Celebrations"),
            TcgdexSetBriefDto(id = "30th", name = "30th Anniversary")
        )

        physicalDtos.forEach { dto ->
            assertTrue(
                "Expected physical set ${dto.id} (${dto.name}) to be kept",
                PhysicalSetFilter.isPhysicalSet(
                    setId = dto.id,
                    setName = dto.name,
                    serieId = dto.serie?.id,
                    serieName = dto.serie?.name,
                    logoUrl = dto.logo,
                    symbolUrl = dto.symbol
                )
            )
        }

        val mixedCount = (digitalDtos + physicalDtos).count { dto ->
            PhysicalSetFilter.isPhysicalSet(
                setId = dto.id,
                setName = dto.name,
                serieId = dto.serie?.id,
                serieName = dto.serie?.name,
                logoUrl = dto.logo,
                symbolUrl = dto.symbol
            )
        }
        assertEquals(physicalDtos.size, mixedCount)
    }

    @Test
    fun collectionFilterAndSort_filtersBySpecialHoloReverseDuplicatesAndSortsCorrectly() {
        fun makeGrouped(
            cardId: String,
            localId: String,
            rarity: String,
            variant: CardVariant,
            quantity: Int,
            unitEur: Double
        ): GroupedCollectionCard {
            val card = CardCatalogEntity(
                cardId = cardId,
                setId = "sv03.5",
                setName = "151",
                localId = localId,
                setCardCount = 165,
                displayNumber = "$localId/165",
                name = cardId,
                rarity = rarity,
                imageUrl = null
            )
            val entry = CollectionEntryDetail(
                item = CollectionItemEntity(
                    id = 1L,
                    cardId = cardId,
                    variant = variant.name,
                    condition = "NM",
                    quantity = quantity
                ),
                unitPriceEur = unitEur,
                unitPricePln = unitEur * 4.3,
                totalValueEur = unitEur * quantity,
                totalValuePln = unitEur * quantity * 4.3,
                totalCostPln = 0.0,
                profitLossPln = unitEur * quantity * 4.3,
                profitLossPercent = 100.0
            )
            return GroupedCollectionCard(
                card = card,
                entries = listOf(entry),
                totalQuantity = quantity,
                unitDisplayPriceEur = unitEur,
                unitDisplayPricePln = unitEur * 4.3,
                totalValueEur = unitEur * quantity,
                totalValuePln = unitEur * quantity * 4.3,
                totalCostPln = 0.0,
                profitLossPln = unitEur * quantity * 4.3,
                profitLossPercent = 100.0
            )
        }

        val commonReverseDup = makeGrouped("sv03.5-025", "025", "Common", CardVariant.REVERSE_HOLO, 2, 1.20)
        val sirHolo = makeGrouped("sv03.5-199", "199", "Special Illustration Rare", CardVariant.HOLO, 1, 95.00)
        val unpricedCommon = makeGrouped("sv03.5-001", "001", "Common", CardVariant.NORMAL, 1, 0.0)

        val all = listOf(commonReverseDup, sirHolo, unpricedCommon)

        assertEquals(3, applyCollectionFilterAndSort(all, CollectionCardsFilter.ALL, CollectionCardsSort.DEFAULT).size)
        assertEquals(listOf("sv03.5-199"), applyCollectionFilterAndSort(all, CollectionCardsFilter.SPECIAL, CollectionCardsSort.DEFAULT).map { it.card.cardId })
        assertEquals(listOf("sv03.5-199"), applyCollectionFilterAndSort(all, CollectionCardsFilter.HOLO, CollectionCardsSort.DEFAULT).map { it.card.cardId })
        assertEquals(listOf("sv03.5-025"), applyCollectionFilterAndSort(all, CollectionCardsFilter.REVERSE, CollectionCardsSort.DEFAULT).map { it.card.cardId })
        assertEquals(listOf("sv03.5-025"), applyCollectionFilterAndSort(all, CollectionCardsFilter.DUPLICATES, CollectionCardsSort.DEFAULT).map { it.card.cardId })

        assertEquals(
            listOf("sv03.5-199", "sv03.5-001", "sv03.5-025"),
            applyCollectionFilterAndSort(all, CollectionCardsFilter.ALL, CollectionCardsSort.RARITY_DESC).map { it.card.cardId }
        )
        assertEquals(
            listOf("sv03.5-025", "sv03.5-199", "sv03.5-001"),
            applyCollectionFilterAndSort(all, CollectionCardsFilter.ALL, CollectionCardsSort.PRICE_ASC).map { it.card.cardId }
        )
        assertEquals(
            listOf("sv03.5-199", "sv03.5-025", "sv03.5-001"),
            applyCollectionFilterAndSort(all, CollectionCardsFilter.ALL, CollectionCardsSort.PRICE_DESC).map { it.card.cardId }
        )
        assertEquals(
            listOf("sv03.5-001", "sv03.5-025", "sv03.5-199"),
            applyCollectionFilterAndSort(all, CollectionCardsFilter.ALL, CollectionCardsSort.NUMBER).map { it.card.cardId }
        )
    }

    @Test
    fun chartRange_excludes1dAndProvidesExpectedRanges() {
        val labels = ChartRange.entries.map { it.label }
        assertFalse(labels.contains("1d"))
        assertEquals(listOf("7d", "30d", "90d", "Od początku"), labels)
    }

    @Test
    fun multiLanguage_cardLanguageAndScopedIdsWorkWithoutColliding() {
        assertEquals(CardLanguage.ENGLISH, CardLanguage.fromApiLanguage("en"))
        assertEquals(CardLanguage.ENGLISH, CardLanguage.fromApiLanguage(null))
        assertEquals(CardLanguage.JAPANESE, CardLanguage.fromApiLanguage("ja"))
        assertEquals(CardLanguage.CHINESE, CardLanguage.fromApiLanguage("zh-tw"))
        assertEquals(CardLanguage.CHINESE, CardLanguage.fromApiLanguage("zh-cn"))

        assertEquals("SV2a", scopedSetId("en", "SV2a"))
        assertEquals("ja:SV2a", scopedSetId("ja", "SV2a"))
        assertEquals("zh-tw:SV2a", scopedSetId("zh-tw", "SV2a"))
        assertEquals("zh-cn:swsh3", scopedSetId("zh-cn", "swsh3"))

        assertEquals("sv03.5-025", scopedCardId("en", "sv03.5-025"))
        assertEquals("ja:SV2a-025", scopedCardId("ja", "SV2a-025"))

        assertEquals("en", inferApiLanguageFromScopedId("sv03.5-025"))
        assertEquals("ja", inferApiLanguageFromScopedId("ja:SV2a-025"))
        assertEquals("zh-tw", inferApiLanguageFromScopedId("zh-tw:SV2a-025"))
        assertEquals("zh-cn", inferApiLanguageFromScopedId("zh-cn:swsh3-001"))

        val jpSet = SetEntity(
            setId = "ja:SV2a",
            name = "ポケモンカード151",
            language = "ja",
            apiSetId = "SV2a"
        )
        assertEquals("SV2a", jpSet.effectiveApiSetId())
        assertEquals("SV2A", jpSet.displaySetCode())
        assertEquals(CardLanguage.JAPANESE, jpSet.cardLanguage())

        val twCard = CardCatalogEntity(
            cardId = "zh-tw:SV2a-025",
            setId = "zh-tw:SV2a",
            setName = "寶可夢卡牌151",
            localId = "025",
            setCardCount = 165,
            displayNumber = "025/165",
            name = "皮卡丘",
            rarity = "Common",
            imageUrl = null,
            language = "zh-tw",
            apiCardId = "SV2a-025"
        )
        assertEquals("SV2a-025", twCard.effectiveApiCardId())
        assertEquals("SV2a", twCard.effectiveApiSetId())
        assertEquals("TW", twCard.languageBadgeLabel())
        assertNull(
            twCard.copy(cardId = "sv03.5-025", setId = "sv03.5", language = "en", apiCardId = "sv03.5-025")
                .languageBadgeLabel()
        )
    }

    @Test
    fun physicalSetFilter_handlesScopedJapaneseAndChineseSetsProperly() {
        val scopedDigitalPocket = SetEntity(
            setId = "ja:A1",
            name = "最強の遺伝子",
            language = "ja",
            apiSetId = "A1"
        )
        val scopedPhysicalJp = SetEntity(
            setId = "ja:SV2a",
            name = "ポケモンカード151",
            language = "ja",
            apiSetId = "SV2a"
        )
        val scopedPhysicalZhCn = SetEntity(
            setId = "zh-cn:swsh3",
            name = "無極力量",
            language = "zh-cn",
            apiSetId = "swsh3"
        )

        assertFalse(PhysicalSetFilter.isPhysicalSet(scopedDigitalPocket))
        assertTrue(PhysicalSetFilter.isPhysicalSet(scopedPhysicalJp))
        assertTrue(PhysicalSetFilter.isPhysicalSet(scopedPhysicalZhCn))
    }

    @Test
    fun backupManager_preservesLanguageAndDefaultsLegacyItemsToEnglish() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val manager = BackupManager(moshi)
        val jpItem = BackupCollectionItemDto(
            cardId = "ja:SV2a-025",
            setId = "ja:SV2a",
            setName = "ポケモンカード151",
            localId = "025",
            setCardCount = 165,
            displayNumber = "025/165",
            name = "ピカチュウ",
            rarity = "Common",
            imageUrl = "https://assets.tcgdex.net/ja/sv/SV2a/025",
            hasNormal = true,
            hasHolo = false,
            hasReverse = true,
            hasFirstEdition = false,
            trendEur = null,
            trendHoloEur = null,
            variant = CardVariant.NORMAL.name,
            condition = "NM",
            quantity = 1,
            purchasePricePln = 15.0,
            addedAt = 1700000000000L,
            language = "ja",
            apiCardId = "SV2a-025"
        )
        val json = manager.serialize(BackupPayloadDto(eurPlnRate = 4.30, items = listOf(jpItem)))
        val restored = manager.deserialize(json)
        assertNotNull(restored)
        assertEquals("ja", restored!!.items.first().language)
        assertEquals("SV2a-025", restored.items.first().apiCardId)

        val legacyJson = """
            {
              "version": 1,
              "exportedAt": 1700000000000,
              "eurPlnRate": 4.3,
              "items": [
                {
                  "cardId": "sv03.5-025",
                  "setId": "sv03.5",
                  "setName": "151",
                  "localId": "025",
                  "setCardCount": 165,
                  "displayNumber": "025/165",
                  "name": "Pikachu",
                  "rarity": "Common",
                  "hasNormal": true,
                  "hasHolo": false,
                  "hasReverse": false,
                  "hasFirstEdition": false,
                  "variant": "NORMAL",
                  "condition": "NM",
                  "quantity": 1,
                  "purchasePricePln": 0.0,
                  "addedAt": 1700000000000
                }
              ]
            }
        """.trimIndent()
        val legacyRestored = manager.deserialize(legacyJson)
        assertNotNull(legacyRestored)
        assertEquals("en", legacyRestored!!.items.first().language)
        assertEquals("", legacyRestored.items.first().apiCardId)
    }

    @Test
    fun buildCardSearchQueryParts_handlesFullSlashNumbersPaddedAndNames() {
        val paddedFull = buildCardSearchQueryParts("025/165")
        assertEquals("025/165", paddedFull.query)
        assertEquals("25/165", paddedFull.altQuery)
        assertEquals("025", paddedFull.localOnly)
        assertEquals("25", paddedFull.altLocalOnly)

        val unpaddedFull = buildCardSearchQueryParts("25/165")
        assertEquals("25/165", unpaddedFull.query)
        assertEquals("025/165", unpaddedFull.altQuery)
        assertEquals("25", unpaddedFull.localOnly)
        assertEquals("025", unpaddedFull.altLocalOnly)

        val shortNum = buildCardSearchQueryParts("25")
        assertEquals("25", shortNum.query)
        assertEquals("025", shortNum.altQuery)
        assertEquals("", shortNum.localOnly)

        val promoCode = buildCardSearchQueryParts("SWSH284")
        assertEquals("SWSH284", promoCode.query)
        assertEquals("", promoCode.altQuery)

        val cardName = buildCardSearchQueryParts("Charizard ex")
        assertEquals("Charizard ex", cardName.query)
        assertEquals("", cardName.altQuery)
    }

    @Test
    fun ocrParser_roiFilteringRejectsBackgroundHpAndMidCardNumbers() {
        val observed = listOf(
            // Background text outside frame (>50% outside or cx > 1.0) -> must be ignored
            OcrObservedLine(text = "999/999", cx = 1.12f, cy = 0.90f, hasSpatialInfo = true),
            OcrObservedLine(text = "Background Poster", cx = 0.50f, cy = 0.08f, hasSpatialInfo = true, insideFrameFraction = 0.35f),
            // Top-right HP value (cx > 0.74) -> must NOT appear in nameCandidates
            OcrObservedLine(text = "330 HP", cx = 0.85f, cy = 0.08f, hasSpatialInfo = true),
            // Actual Title Zone (X: 0.04..0.74, Y: 0.02..0.17)
            OcrObservedLine(text = "Charizard ex", cx = 0.32f, cy = 0.08f, hasSpatialInfo = true),
            // Mid-card attack text & damage -> must NOT be parsed as card number or name
            OcrObservedLine(text = "Burning Darkness 180+", cx = 0.45f, cy = 0.62f, hasSpatialInfo = true),
            OcrObservedLine(text = "006/151", cx = 0.30f, cy = 0.52f, hasSpatialInfo = true),
            // Copyright line in bottom strip without card number -> ignored for standalone digits
            OcrObservedLine(text = "©2023 Pokémon / Nintendo", cx = 0.72f, cy = 0.96f, hasSpatialInfo = true),
            // Valid card number in Bottom-Left Number Zone (Y: 0.85..0.99, X: 0.02..0.55)
            OcrObservedLine(text = "006/165", cx = 0.16f, cy = 0.93f, hasSpatialInfo = true)
        )

        val parsed = CardOcrParser.parseObservedLines(observed)
        assertEquals("006/165", parsed.fullNumber)
        assertEquals("006", parsed.localNumber)
        assertEquals("6/165", parsed.normalizedFullNumber)
        assertEquals(165, parsed.expectedSetCount)
        assertTrue(parsed.hasNumberZoneDetection)
        assertTrue(parsed.hasTitleZoneText)
        assertEquals(OcrTitleScript.LATIN, parsed.detectedTitleScript)
        assertEquals(listOf("Charizard ex"), parsed.nameCandidates)
        assertFalse(parsed.nameCandidates.any { it.contains("330", ignoreCase = true) || it.contains("HP", ignoreCase = true) })
    }

    @Test
    fun ocrParser_supportsAllFooterFormatsAndStandaloneBottomNumbers() {
        val rc = CardOcrParser.parseObservedLines(
            listOf(OcrObservedLine("RC01/RC32", cx = 0.20f, cy = 0.92f, hasSpatialInfo = true))
        )
        assertEquals("RC01/RC32", rc.fullNumber)
        assertEquals("RC1/RC32", rc.normalizedFullNumber)

        val sh = CardOcrParser.parseObservedLines(
            listOf(OcrObservedLine("SH01/SH11", cx = 0.20f, cy = 0.92f, hasSpatialInfo = true))
        )
        assertEquals("SH01/SH11", sh.fullNumber)

        val sl = CardOcrParser.parseObservedLines(
            listOf(OcrObservedLine("SL01/SL12", cx = 0.20f, cy = 0.92f, hasSpatialInfo = true))
        )
        assertEquals("SL01/SL12", sl.fullNumber)

        val jaPromo = CardOcrParser.parseObservedLines(
            listOf(
                OcrObservedLine("ピカチュウ", cx = 0.30f, cy = 0.09f, hasSpatialInfo = true),
                OcrObservedLine("001/S-P", cx = 0.18f, cy = 0.93f, hasSpatialInfo = true)
            )
        )
        assertEquals("001/S-P", jaPromo.fullNumber)
        assertEquals("1/S-P", jaPromo.normalizedFullNumber)
        assertEquals("S-P", jaPromo.setCodeHint)
        assertEquals(OcrTitleScript.JAPANESE, jaPromo.detectedTitleScript)

        val promoCode = CardOcrParser.parseObservedLines(
            listOf(OcrObservedLine("PROMO 012", cx = 0.18f, cy = 0.93f, hasSpatialInfo = true))
        )
        assertEquals("PROMO012", promoCode.fullNumber)
        assertEquals("12", promoCode.normalizedLocalNumber)

        // Vintage bottom-right standalone number with attack damage ignored
        val vintageStandalone = CardOcrParser.parseObservedLines(
            listOf(
                OcrObservedLine("Charizard", cx = 0.30f, cy = 0.09f, hasSpatialInfo = true),
                OcrObservedLine("Fire Spin 100", cx = 0.45f, cy = 0.65f, hasSpatialInfo = true),
                OcrObservedLine("004", cx = 0.88f, cy = 0.93f, hasSpatialInfo = true)
            )
        )
        assertNull(vintageStandalone.fullNumber)
        assertEquals("004", vintageStandalone.localNumber)
        assertEquals("4", vintageStandalone.normalizedLocalNumber)
    }

    @Test
    fun ocrParserAndScorer_handlesJapaneseAndChineseTitlesWithoutFalsePenalty() {
        val enPikachu = CardCatalogEntity(
            cardId = "sv03.5-025",
            setId = "sv03.5",
            setName = "151",
            localId = "025",
            setCardCount = 165,
            displayNumber = "025/165",
            name = "Pikachu",
            rarity = "Common",
            category = "Pokemon",
            imageUrl = null
        )
        val jpPikachu = enPikachu.copy(
            cardId = "ja:SV2a-025",
            setId = "ja:SV2a",
            setName = "ポケモンカード151",
            name = "ピカチュウ",
            language = "ja",
            apiCardId = "SV2a-025"
        )
        val zhMewtwo = enPikachu.copy(
            cardId = "zh-tw:SV2a-150",
            setId = "zh-tw:SV2a",
            setName = "寶可夢卡牌151",
            localId = "150",
            displayNumber = "150/165",
            name = "超夢",
            language = "zh-tw",
            apiCardId = "SV2a-150"
        )

        // 1. Japanese title + bottom number against English-only catalog candidate -> Confident, no penalty!
        val jaFrame = CardOcrParser.parseObservedLines(
            listOf(
                OcrObservedLine("ピカチュウ", cx = 0.30f, cy = 0.09f, hasSpatialInfo = true),
                OcrObservedLine("025/165", cx = 0.16f, cy = 0.93f, hasSpatialInfo = true)
            )
        )
        assertEquals(OcrTitleScript.JAPANESE, jaFrame.detectedTitleScript)
        assertTrue(jaFrame.hasTitleZoneText)
        val enFallbackRes = OcrCandidateScorer.evaluate(jaFrame, listOf(enPikachu))
        assertTrue(enFallbackRes is OcrMatchResolution.Confident)

        // 2. When both EN and JA exist in pool, Japanese title picks JA card over EN card
        val jaPreferredRes = OcrCandidateScorer.evaluate(jaFrame, listOf(enPikachu, jpPikachu))
        assertTrue(jaPreferredRes is OcrMatchResolution.Confident)
        assertEquals("ja:SV2a-025", (jaPreferredRes as OcrMatchResolution.Confident).candidate.card.cardId)

        // 3. 2-char Chinese title ("超夢") is preserved and scores confidently
        val zhFrame = CardOcrParser.parseObservedLines(
            listOf(
                OcrObservedLine("超夢", cx = 0.25f, cy = 0.09f, hasSpatialInfo = true),
                OcrObservedLine("150/165", cx = 0.16f, cy = 0.93f, hasSpatialInfo = true)
            )
        )
        assertEquals(OcrTitleScript.CHINESE, zhFrame.detectedTitleScript)
        assertEquals(listOf("超夢"), zhFrame.nameCandidates)
        val zhRes = OcrCandidateScorer.evaluate(zhFrame, listOf(zhMewtwo))
        assertTrue(zhRes is OcrMatchResolution.Confident)

        // 4. Japanese & Chinese basic energies are excluded just like English basic energy
        val jaBasicEnergy = enPikachu.copy(
            cardId = "ja:SVE-002",
            name = "基本炎エネルギー",
            category = "Energy",
            rarity = "Common"
        )
        val zhBasicEnergy = enPikachu.copy(
            cardId = "zh-tw:SVE-002",
            name = "基本火能量",
            category = "Energy",
            rarity = "Common"
        )
        assertTrue(jaBasicEnergy.isBasicEnergy())
        assertTrue(zhBasicEnergy.isBasicEnergy())
    }

    @Test
    fun enabledLanguages_prefsSnapshotAndOcrResolutionRespectStrictLanguageScope() {
        // 1. Single-language preferences expose singleEnabledLanguage & ordered API languages
        val singleEn = VaultPrefsSnapshot(enabledLanguages = setOf(CardLanguage.ENGLISH))
        assertEquals(CardLanguage.ENGLISH, singleEn.singleEnabledLanguage)
        assertEquals(listOf("en"), singleEn.enabledApiLanguages)

        val singleJp = VaultPrefsSnapshot(enabledLanguages = setOf(CardLanguage.JAPANESE))
        assertEquals(CardLanguage.JAPANESE, singleJp.singleEnabledLanguage)
        assertEquals(listOf("ja"), singleJp.enabledApiLanguages)

        val singleZh = VaultPrefsSnapshot(enabledLanguages = setOf(CardLanguage.CHINESE))
        assertEquals(CardLanguage.CHINESE, singleZh.singleEnabledLanguage)
        assertEquals(listOf("zh-tw", "zh-cn"), singleZh.enabledApiLanguages)

        // Empty set safely falls back to ENGLISH
        val emptyFallback = VaultPrefsSnapshot(enabledLanguages = emptySet())
        assertEquals(listOf(CardLanguage.ENGLISH), emptyFallback.orderedEnabledLanguages())

        // 2. Single-language OCR resolution NEVER searches other languages regardless of OCR script
        val jaFrame = ParsedOcrFrame(
            fullNumber = "001/S-P",
            localNumber = "001",
            rawSetDenominator = "S-P",
            detectedTitleScript = OcrTitleScript.JAPANESE
        )
        val enOnlyRes = resolveOcrSearchLanguages(jaFrame, listOf(CardLanguage.ENGLISH))
        assertEquals(listOf("en") to listOf("en"), enOnlyRes)

        val latinFrame = ParsedOcrFrame(
            fullNumber = "025/165",
            localNumber = "025",
            detectedTitleScript = OcrTitleScript.LATIN
        )
        val jpOnlyRes = resolveOcrSearchLanguages(latinFrame, listOf(CardLanguage.JAPANESE))
        assertEquals(listOf("ja") to listOf("ja"), jpOnlyRes)

        val zhOnlyRes = resolveOcrSearchLanguages(latinFrame, listOf(CardLanguage.CHINESE))
        assertEquals(listOf("zh-tw", "zh-cn") to listOf("zh-tw", "zh-cn"), zhOnlyRes)

        // 3. Multi-language OCR resolution excludes disabled languages (e.g. JP+ZH never includes EN)
        val jpZhWithJaScript = resolveOcrSearchLanguages(
            jaFrame,
            listOf(CardLanguage.JAPANESE, CardLanguage.CHINESE)
        )
        assertEquals(listOf("ja") to listOf("ja"), jpZhWithJaScript)

        val jpZhWithLatinFallback = resolveOcrSearchLanguages(
            latinFrame,
            listOf(CardLanguage.JAPANESE, CardLanguage.CHINESE)
        )
        assertFalse(jpZhWithLatinFallback.first.contains("en"))
        assertFalse(jpZhWithLatinFallback.second.contains("en"))
        assertEquals(listOf("ja", "zh-tw", "zh-cn"), jpZhWithLatinFallback.first)
    }
}

