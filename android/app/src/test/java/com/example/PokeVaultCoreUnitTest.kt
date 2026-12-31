package com.example

import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.SetEntity
import com.example.data.local.VaultPrefsSnapshot
import com.example.data.remote.TcgdexCardDetailDto
import com.example.data.remote.TcgdexCardmarketPricingDto
import com.example.data.remote.CardmarketPriceGuideClient
import com.example.data.remote.TcgdexPricingDto
import com.example.data.repository.BackupCollectionItemDto
import com.example.data.repository.BackupManager
import com.example.data.repository.BackupPayloadDto
import com.example.data.source.DatabaseZipImporter
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.ChartRange
import com.example.domain.model.CollectionEntryDetail
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.OcrMatchResolution
import com.example.domain.model.PhysicalSetFilter
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.availableVariants
import com.example.domain.model.buildCardSearchQueryParts
import com.example.domain.model.cardLanguage
import com.example.domain.model.cardNumberGroupKey
import com.example.domain.model.displaySetCode
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.hasManualPriceOverride
import com.example.domain.model.iconUrl
import com.example.domain.model.inferApiLanguageFromScopedId
import com.example.domain.model.isBasicEnergy
import com.example.domain.model.isSpecialRarityBucket
import com.example.domain.model.languageBadgeLabel
import com.example.domain.model.logoImageUrl
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.printVariantLabel
import com.example.domain.model.rarityDisplayPriority
import com.example.domain.model.scopedCardId
import com.example.domain.model.scopedSetId
import com.example.domain.model.symbolImageUrl
import com.example.domain.model.thumbnailImageUrl
import com.example.ui.screens.CollectionCardsFilter
import com.example.ui.screens.CollectionCardsSort
import com.example.ui.screens.applyCollectionFilterAndSort
import com.example.ui.screens.buildAvailableCollectionFilters
import com.example.ui.screens.buildUnifiedSetChecklistItems
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PokeVaultCoreUnitTest {



    @Test
    fun variantAvailability_respectsReverseHoloAndNormalFlags() {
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
            hasReverse = true
        )

        val variants = pikachu.availableVariants()
        assertTrue(variants.contains(CardVariant.NORMAL))
        assertTrue(variants.contains(CardVariant.REVERSE_HOLO))
        assertFalse(variants.contains(CardVariant.HOLO))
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
    fun promoCardWithoutImage_preservesExactDatabaseRarityNearSar() {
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
            hasHolo = true
        )
        val mcDonaldsPromo = galarianMoltres.copy(
            cardId = "mcd26-001",
            setId = "mcd26",
            setName = "McDonald's Promos 2026",
            rarity = "Black Star Promo"
        )

        assertNull(galarianMoltres.thumbnailImageUrl())
        assertEquals("Promo", galarianMoltres.normalizedRarityBucket())
        assertEquals("Black Star Promo", mcDonaldsPromo.normalizedRarityBucket())
        assertTrue(isSpecialRarityBucket("Promo"))
        assertTrue(isSpecialRarityBucket("Black Star Promo"))
        assertTrue(rarityDisplayPriority("Black Star Promo") < rarityDisplayPriority("Common"))
        assertTrue(rarityDisplayPriority("Special illustration rare") <= rarityDisplayPriority("Black Star Promo"))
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
    fun parseModuleArchiveStream_importsModularEraZipCorrectly() {
        val moshi = com.squareup.moshi.Moshi.Builder().build()
        val tempRoot = java.nio.file.Files.createTempDirectory("pokevault_module_test").toFile()
        try {
            val stagingDir = java.io.File(tempRoot, "staging").apply { mkdirs() }
            val modulesRoot = java.io.File(tempRoot, "modules").apply { mkdirs() }

            val zipBytes = java.io.ByteArrayOutputStream().apply {
                java.util.zip.ZipOutputStream(this).use { zos ->
                    fun addEntry(name: String, content: ByteArray) {
                        zos.putNextEntry(java.util.zip.ZipEntry(name))
                        zos.write(content)
                        zos.closeEntry()
                    }
                    addEntry(
                        "manifest.json",
                        """
                        {
                          "moduleId": "ME",
                          "builtAt": "2026-12-16T18:02:06+00:00",
                          "schemaVersion": "1.0.0",
                          "cmCacheUpdatedAt": "2026-12-16T16:35:51+00:00",
                          "counts": {
                            "sets": 3,
                            "cardsTotal": 3,
                            "cardsMapped": 2,
                            "sealedTotal": 1,
                            "sealedMapped": 1
                          }
                        }
                        """.trimIndent().toByteArray(Charsets.UTF_8)
                    )
                    addEntry(
                        "set_info.json",
                        """
                        [
                          {
                            "id": "ME01",
                            "name": "ME01: Mega Evolution",
                            "era": "Mega Evolution",
                            "language": "en",
                            "code": "MEG",
                            "releaseDate": "2025-09-26T00:00:00",
                            "imagePath": "images/ME01_set.webp"
                          },
                          {
                            "id": "ME01_JP",
                            "name": "Mega Evolution JP",
                            "era": "Mega Evolution",
                            "language": "jp",
                            "code": "M1",
                            "releaseDate": "2025-08-01T00:00:00"
                          },
                          {
                            "id": "ME01_ZH",
                            "name": "Mega Evolution ZH",
                            "era": "Mega Evolution",
                            "language": "zh",
                            "code": "M1C",
                            "releaseDate": "2025-09-01T00:00:00"
                          }
                        ]
                        """.trimIndent().toByteArray(Charsets.UTF_8)
                    )
                    addEntry(
                        "card_info.json",
                        """
                        [
                          {
                            "id": "ME01-001",
                            "setId": "ME01",
                            "name": "Bulbasaur",
                            "number": "001/132",
                            "rarity": "Common",
                            "cardmarketId": 851072,
                            "imagePath": "images/ME01_card_001.webp"
                          },
                          {
                            "id": "ME01-PROMO",
                            "setId": "ME01",
                            "name": "Alakazam (Staff)",
                            "number": null,
                            "cardmarketId": null,
                            "imagePath": "images/ME01_card_promo.webp"
                          },
                          {
                            "id": "ME01_JP-001",
                            "setId": "ME01_JP",
                            "name": "フシギダネ",
                            "number": "001/100",
                            "cardmarketId": 900001,
                            "imagePath": "images/ME01_JP_001.webp"
                          }
                        ]
                        """.trimIndent().toByteArray(Charsets.UTF_8)
                    )
                    addEntry(
                        "sealed_info.json",
                        """
                        [
                          {
                            "id": "ME01-etb-gardevoir",
                            "setId": "ME01",
                            "name": "Mega Evolution Elite Trainer Box [Mega Gardevoir]",
                            "cardmarketId": 834831,
                            "imagePath": "images/ME01_sealed_etb.webp"
                          }
                        ]
                        """.trimIndent().toByteArray(Charsets.UTF_8)
                    )
                    addEntry("images/ME01_set.webp", byteArrayOf(1, 2, 3, 4))
                    addEntry("images/ME01_card_001.webp", byteArrayOf(1, 2, 3, 4))
                    addEntry("images/ME01_card_promo.webp", byteArrayOf(1, 2, 3, 4))
                    addEntry("images/ME01_JP_001.webp", byteArrayOf(1, 2, 3, 4))
                    addEntry("images/ME01_sealed_etb.webp", byteArrayOf(1, 2, 3, 4))
                }
            }.toByteArray()

            val parsed = com.example.data.source.DatabaseZipImporter.parseModuleArchiveStream(
                moshi = moshi,
                inputStream = java.io.ByteArrayInputStream(zipBytes),
                stagingMediaDir = stagingDir,
                modulesRootDir = modulesRoot
            )

            assertEquals("ME", parsed.moduleId)
            assertEquals("Mega Evolution", parsed.eraLabel)
            assertEquals("1.0.0", parsed.schemaVersion)
            // Dynamic languages: EN, JP and ZH are all imported
            assertEquals(3, parsed.sets.size)
            val enSet = parsed.sets.first { it.setId == "ME01" }
            assertEquals("en", enSet.language)
            assertEquals("MEG", enSet.apiSetId)
            assertEquals("2025-09-26", enSet.releaseDate)
            assertTrue(enSet.logoUrl!!.endsWith("ME01_set.webp"))
            assertEquals(2, enSet.totalCount)

            val jpSet = parsed.sets.first { it.setId == "ME01_JP" }
            assertEquals("ja", jpSet.language)

            assertEquals(3, parsed.cards.size)
            val bulbasaur = parsed.cards.first { it.cardId == "ME01-001" }
            assertEquals("Bulbasaur", bulbasaur.name)
            assertEquals("001/132", bulbasaur.displayNumber)
            assertEquals("Common", bulbasaur.rarity)
            assertEquals(851072L, bulbasaur.cardmarketProductId)
            assertTrue(bulbasaur.imageUrl!!.endsWith("ME01_card_001.webp"))

            val promo = parsed.cards.first { it.cardId == "ME01-PROMO" }
            assertEquals("Alakazam (Staff)", promo.name)
            assertNull(promo.cardmarketProductId)

            assertEquals(1, parsed.sealedProducts.size)
            val etb = parsed.sealedProducts.first()
            assertEquals("ME01-etb-gardevoir", etb.sealedId)
            assertEquals("MEG", etb.setCode)
            assertEquals(834831L, etb.cardmarketProductId)
            assertTrue(etb.imageUrl!!.endsWith("ME01_sealed_etb.webp"))
            assertEquals(5, parsed.extractedImagesCount)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun scannerMatcher_handlesFuzzyOcrAndVisualHashFallback() {
        val bulbasaur = CardCatalogEntity(
            cardId = "ME01-001",
            setId = "ME01",
            setName = "ME01: Mega Evolution",
            localId = "001",
            setCardCount = 132,
            displayNumber = "001/132",
            name = "Bulbasaur",
            rarity = "Common",
            imageUrl = null,
            language = "en"
        )
        val pikachuJp = CardCatalogEntity(
            cardId = "SP-214",
            setId = "S-P",
            setName = "S-P Promos",
            localId = "214",
            setCardCount = 0,
            displayNumber = "214/S-P",
            name = "ピカチュウ",
            rarity = "Promo",
            imageUrl = null,
            language = "ja"
        )
        val charizard = CardCatalogEntity(
            cardId = "ME01-006",
            setId = "ME01",
            setName = "ME01: Mega Evolution",
            localId = "006",
            setCardCount = 132,
            displayNumber = "006/132",
            name = "Charizard ex",
            rarity = "Double Rare",
            imageUrl = null,
            language = "en"
        )

        val catalog = listOf(bulbasaur, pikachuJp, charizard)

        // 1. OCR confusion O01/I32 -> exact single match on 001/132
        val res1 = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "O01/I32",
            catalogCards = catalog
        )
        assertTrue(res1.isConfidentSingleMatch)
        assertEquals("ME01-001", res1.matches.first().card.cardId)

        // 2. JP promo number 214/S-P -> matches JP card regardless of language
        val res2 = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "214/S-P",
            catalogCards = catalog
        )
        assertTrue(res2.isConfidentSingleMatch)
        assertEquals("SP-214", res2.matches.first().card.cardId)

        // 3. Random non-number text -> must return NO matches!
        val res3 = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "living room chair",
            catalogCards = catalog
        )
        assertTrue(res3.matches.isEmpty())

        // 4. SWSH284, standalone 049 across EN/JP/promo cards -> returns ALL cards with that number!
        val swshPromo = CardCatalogEntity(
            cardId = "SWSHP-284",
            setId = "SWSHP",
            setName = "SWSH Black Star Promos",
            localId = "SWSH284",
            setCardCount = 0,
            displayNumber = "SWSH284",
            name = "Eevee V",
            rarity = "Promo",
            imageUrl = null,
            language = "en"
        )
        val barePromo = CardCatalogEntity(
            cardId = "WOTC-049",
            setId = "WOTCP",
            setName = "Wizards Black Star Promos",
            localId = "049",
            setCardCount = 0,
            displayNumber = "49",
            name = "Snorlax",
            rarity = "Promo",
            imageUrl = null,
            language = "en"
        )
        val svpPromo = CardCatalogEntity(
            cardId = "SVP-049",
            setId = "SVP",
            setName = "SV Black Star Promos",
            localId = "SVP 049",
            setCardCount = 0,
            displayNumber = "SVP 049",
            name = "Mega Gardevoir ex",
            rarity = "Promo",
            imageUrl = null,
            language = "en"
        )
        val jp049 = CardCatalogEntity(
            cardId = "SV8-049",
            setId = "SV8",
            setName = "Super Electric Breaker",
            localId = "049",
            setCardCount = 106,
            displayNumber = "049/106",
            name = "Pikachu ex",
            rarity = "RR",
            imageUrl = null,
            language = "ja"
        )
        val promoCatalog = catalog + listOf(swshPromo, barePromo, svpPromo, jp049)

        val resSwsh = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "SWSH 284",
            catalogCards = promoCatalog
        )
        assertTrue(resSwsh.isConfidentSingleMatch)
        assertEquals("SWSHP-284", resSwsh.matches.first().card.cardId)

        val resAll049 = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "©2025 Pokémon 049",
            catalogCards = promoCatalog
        )
        assertEquals(3, resAll049.matches.size)
        assertEquals(
            setOf("WOTC-049", "SVP-049", "SV8-049"),
            resAll049.matches.map { it.card.cardId }.toSet()
        )

        // 5. Black Star Promo star symbol narrows results strictly to promo cards
        val resPromoOnly = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "★ 049\nIllus. Ken Sugimori\n(c) Pokemon 2025",
            catalogCards = promoCatalog
        )
        assertTrue(resPromoOnly.isPromoDetected)
        assertEquals(setOf("WOTC-049", "SVP-049"), resPromoOnly.matches.map { it.card.cardId }.toSet())

        // 6. Japanese rarity (AR / RR) narrows results to Japanese cards
        val resJpAr = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "049/106 AR\nIllus. 2024\n©Pokémon",
            catalogCards = promoCatalog
        )
        assertEquals("AR", resJpAr.detectedJpRarity)
        assertTrue(resJpAr.isConfidentSingleMatch)
        assertEquals("SV8-049", resJpAr.matches.first().card.cardId)

        // 7. Set code ("MEG EN", "m2a", "JTG EN") boosts matching set card to #1
        val megCard = CardCatalogEntity(
            cardId = "MEG-012",
            setId = "MEG",
            setName = "Mega Evolution",
            localId = "012",
            setCardCount = 180,
            displayNumber = "012/180",
            name = "Charizard ex",
            rarity = "RR",
            imageUrl = null,
            language = "en"
        )
        val other012 = CardCatalogEntity(
            cardId = "AAA-012",
            setId = "AAA",
            setName = "Alpha Set",
            localId = "012",
            setCardCount = 180,
            displayNumber = "012/180",
            name = "Bulbasaur",
            rarity = "Common",
            imageUrl = null,
            language = "en"
        )
        val resSetBoost = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "MEG EN 012/180\nIllus. Arita\n(c) Pokemon",
            catalogCards = listOf(other012, megCard)
        )
        assertEquals("MEG", resSetBoost.detectedSetCode)
        assertEquals(com.example.scanner.DetectedCardLanguage.EN, resSetBoost.detectedLanguage)
        assertEquals("MEG-012", resSetBoost.matches.first().card.cardId)

        // 8. "EN" next to set tag (including digit-leading tag like "30C EN") immediately filters out Japanese cards,
        //    and "30C" is recognized as a set tag (NOT mistaken for card number 30!)
        val en30c = CardCatalogEntity(
            cardId = "30C-049",
            setId = "30C",
            setName = "30th Collection",
            localId = "049",
            setCardCount = 106,
            displayNumber = "049/106",
            name = "Pikachu",
            rarity = "Rare",
            imageUrl = null,
            language = "en"
        )
        val jpM2a = CardCatalogEntity(
            cardId = "M2A-049",
            setId = "m2a",
            setName = "Mega Pack JP",
            localId = "049",
            setCardCount = 106,
            displayNumber = "049/106",
            name = "Pikachu JP",
            rarity = "RR",
            imageUrl = null,
            language = "ja"
        )
        val mixedLangPool = listOf(en30c, jpM2a, jp049)

        val res30cEn = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "G 30C EN 049/106",
            catalogCards = mixedLangPool
        )
        assertEquals("049/106", res30cEn.detectedNumber)
        assertEquals("30C", res30cEn.detectedSetCode)
        assertEquals(com.example.scanner.DetectedCardLanguage.EN, res30cEn.detectedLanguage)
        assertEquals(listOf("30C-049"), res30cEn.matches.map { it.card.cardId })

        // 9. Japanese set tag "m2a" or Japanese rarity "RR" / "SAR" filters out English cards and ranks m2a #1
        val resJpM2a = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "H m2a 049/106 RR",
            catalogCards = mixedLangPool
        )
        assertEquals("M2A", resJpM2a.detectedSetCode)
        assertEquals("RR", resJpM2a.detectedJpRarity)
        assertEquals(com.example.scanner.DetectedCardLanguage.JA, resJpM2a.detectedLanguage)
        assertTrue(resJpM2a.matches.none { it.card.language == "en" })
        assertEquals("M2A-049", resJpM2a.matches.first().card.cardId)

        // 10. Curved Black Star Promo OCR fragment ("ROMO" / visual star) filters strictly to promo cards
        val resCurvedPromo = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "SVP EN 049 ROMO",
            catalogCards = promoCatalog + en30c
        )
        assertTrue(resCurvedPromo.isPromoDetected)
        assertEquals(com.example.scanner.DetectedCardLanguage.EN, resCurvedPromo.detectedLanguage)
        assertTrue(resCurvedPromo.matches.all { it.card.cardId in setOf("SVP-049", "WOTC-049") })
        assertEquals("SVP-049", resCurvedPromo.matches.first().card.cardId)

        // 11. Real-world OCR edge cases found by scanning SCRAPnMAP sets:
        //     - Glued split-badge EN ("PFLENI", "IM26EN", "MEPEN")
        //     - Glued 4th-digit rarity dot on denominator ("001/1920" -> "001/192")
        //     - 7-digit merged slash on gold Hyper Rare ("2184162" -> "218/162")
        //     - Glued JP rarity + DB full-name rarity mapping ("205/16S2SAR" -> "205/165" + "Special Art Rare")
        //     - Alternate art trailing letter ("055a/111") & JP dot-promo ("OO'/SV.P" -> "001/SV-P")
        val pflCard = CardCatalogEntity("ME02-095", "ME02", "Phantasmal Flames", "095", 94, "095/094", "Gengar", "Illustration Rare", imageUrl = null, language = "en")
        val rclCard = CardCatalogEntity("SWSH02-001", "SWSH02", "Rebel Clash", "001", 192, "001/192", "Caterpie", "Common", imageUrl = null, language = "en")
        val tefGold = CardCatalogEntity("SV05-218", "SV05", "Temporal Forces", "218", 162, "218/162", "Iron Crown ex", "Hyper Rare", imageUrl = null, language = "en")
        val sv2aCommon = CardCatalogEntity("SV2A-205-C", "SV2A", "151", "205", 165, "205/165", "Mew ex", "Super Rare", imageUrl = null, language = "ja")
        val sv2aSar = CardCatalogEntity("SV2A-205-SAR", "SV2A", "151", "205", 165, "205/165", "Mew ex SAR", "Special Art Rare", imageUrl = null, language = "ja")
        val altArt = CardCatalogEntity("SMAA-055A", "SMAA", "Alternate Art Promos", "055a", 111, "055a/111", "Zeraora GX", "Promo", imageUrl = null, language = "en")
        val svpJp = CardCatalogEntity("SVPJP-001", "SVP_JP", "Promo Cards", "001", 0, "001/SV-P", "Pikachu", "Promo", imageUrl = null, language = "ja")
        val realEdgePool = listOf(pflCard, rclCard, tefGold, sv2aCommon, sv2aSar, altArt, svpJp)

        val resGluedEn = com.example.scanner.CardScannerMatcher.matchByNumber("D PFLENI 095/094", realEdgePool)
        assertEquals("PFL", resGluedEn.detectedSetCode)
        assertEquals(com.example.scanner.DetectedCardLanguage.EN, resGluedEn.detectedLanguage)
        assertEquals("ME02-095", resGluedEn.matches.first().card.cardId)

        val resGluedDot = com.example.scanner.CardScannerMatcher.matchByNumber("D 001/1920", realEdgePool)
        assertEquals("SWSH02-001", resGluedDot.matches.first().card.cardId)

        val resMerged7 = com.example.scanner.CardScannerMatcher.matchByNumber("aki CG Works 2184162", realEdgePool)
        assertEquals("SV05-218", resMerged7.matches.first().card.cardId)

        val resGluedSar = com.example.scanner.CardScannerMatcher.matchByNumber("205/16S2SAR", realEdgePool)
        assertEquals("SAR", resGluedSar.detectedJpRarity)
        assertEquals("SV2A-205-SAR", resGluedSar.matches.first().card.cardId)

        val resAltA = com.example.scanner.CardScannerMatcher.matchByNumber("055a/111", realEdgePool)
        assertEquals("SMAA-055A", resAltA.matches.first().card.cardId)

        val resDotSvP = com.example.scanner.CardScannerMatcher.matchByNumber("OO'/SV.P", realEdgePool)
        assertTrue(resDotSvP.isPromoDetected)
        assertEquals(com.example.scanner.DetectedCardLanguage.JA, resDotSvP.detectedLanguage)
        assertEquals("SVPJP-001", resDotSvP.matches.first().card.cardId)
    }

    @Test
    fun resolveModuleIdConflicts_preservesBothConflictingSets() {
        val jpSet = com.example.data.local.SetEntity(
            setId = "SV10",
            name = "The Glory of Team Rocket",
            language = "ja",
            apiSetId = "SV10"
        )
        val jpCard = CardCatalogEntity(
            cardId = "SV10-001",
            setId = "SV10",
            setName = "The Glory of Team Rocket",
            localId = "001",
            setCardCount = 98,
            displayNumber = "001/098",
            name = "Team Rocket's Tarountula",
            rarity = "Common",
            imageUrl = null,
            language = "ja",
            apiCardId = "SV10-001"
        )
        val jpCatalog = com.example.data.source.ParsedModuleCatalog(
            moduleId = "SV_JP",
            eraLabel = "Scarlet & Violet (JP)",
            builtAt = "",
            schemaVersion = "1.0.0",
            sets = listOf(jpSet),
            cards = listOf(jpCard),
            sealedProducts = emptyList(),
            extractedImagesCount = 0
        )

        val resolved = com.example.data.source.DatabaseZipImporter.resolveModuleIdConflicts(
            parsed = jpCatalog,
            otherModuleSetIds = setOf("SV10")
        )
        assertEquals("SV_JP_SV10", resolved.sets.first().setId)
        assertEquals("SV10", resolved.sets.first().apiSetId)
        assertEquals("The Glory of Team Rocket", resolved.sets.first().name)
        assertEquals("SV_JP_SV10__SV10-001", resolved.cards.first().cardId)
        assertEquals("SV_JP_SV10", resolved.cards.first().setId)
    }

    @Test
    fun detectBlackStarPromoVisual_detectsSmallLowContrastPromoStarAndRejectsRectPill() {
        val w = 440
        val h = 140
        // 1. Synthetic small, soft/low-contrast 5-point Black Star Promo on a card strip (star height ~34px = 24% of strip)
        val promoLuma = IntArray(w * h) { 210 }
        val cx = 310f
        val cy = 74f
        val rOut = 18f
        val rIn = 7.5f
        val vx = FloatArray(10)
        val vy = FloatArray(10)
        for (i in 0 until 10) {
            val ang = -kotlin.math.PI / 2.0 + i * (kotlin.math.PI / 5.0)
            val r = if (i % 2 == 0) rOut else rIn
            vx[i] = (cx + r * kotlin.math.cos(ang)).toFloat()
            vy[i] = (cy + r * kotlin.math.sin(ang)).toFloat()
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var inside = false
                var j = 9
                for (i in 0 until 10) {
                    if ((vy[i] > y) != (vy[j] > y)) {
                        val xInt = vx[i] + (y - vy[i]) * (vx[j] - vx[i]) / (vy[j] - vy[i])
                        if (x < xInt) inside = !inside
                    }
                    j = i
                }
                if (inside) {
                    promoLuma[y * w + x] = 45
                }
            }
        }
        // Subtle blurred grey "PROMO" arch inside star (simulating small card where white letters lose contrast)
        for (y in (cy - 4).toInt()..(cy + 5).toInt()) {
            for (x in (cx - 8).toInt()..(cx + 8).toInt()) {
                val dx = x - cx
                val dy = y - (cy + 5f)
                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                if (kotlin.math.abs(dist - 9f) <= 2.5f && dy < 0f) {
                    promoLuma[y * w + x] = 130
                }
            }
        }
        assertTrue(
            com.example.scanner.ScannerPhotoProcessor.detectBlackStarPromoVisual(promoLuma, w, h)
        )

        // 2. Solid black rectangular set pill "[PFL EN]" should NOT trigger Black Star Promo
        val pillLuma = IntArray(w * h) { 225 }
        for (y in 45..95) {
            for (x in 40..170) {
                pillLuma[y * w + x] = 25
            }
        }
        assertFalse(
            com.example.scanner.ScannerPhotoProcessor.detectBlackStarPromoVisual(pillLuma, w, h)
        )
    }

    @Test
    fun cardScannerMatcher_strictSetFilter_3vs8Recovery_andSameCardVariantsAutoOpen() {
        val m2aCard = CardCatalogEntity("M2A-083", "m2a", "MEGA Dream ex", "083", 193, "083/193", "Gengar", "Rare", imageUrl = null, language = "ja")
        val otherSetSameNum = CardCatalogEntity("SV10-083", "SV10", "Other JP Set", "083", 193, "083/193", "Pikachu", "Rare", imageUrl = null, language = "ja")
        val otherSet198 = CardCatalogEntity("SV01-083", "SV01", "Scarlet & Violet", "083", 198, "083/198", "Magnemite", "Common", imageUrl = null, language = "en")

        // 1. Detected set code "m2a" filters strictly to ONLY cards from set m2a
        val resStrictSet = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "m2a 083/193",
            catalogCards = listOf(otherSetSameNum, m2aCard, otherSet198)
        )
        assertEquals("M2A", resStrictSet.detectedSetCode)
        assertEquals(listOf("M2A-083"), resStrictSet.matches.map { it.card.cardId })
        assertTrue(resStrictSet.isConfidentSingleMatch)

        // 2. 3 <-> 8 OCR confusion recovery ("083/198" read on m2a card "083/193") still resolves ONLY M2A-083
        val resThreeEight = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "m2a 083/198",
            catalogCards = listOf(otherSet198, m2aCard)
        )
        assertEquals(listOf("M2A-083"), resThreeEight.matches.map { it.card.cardId })
        assertTrue(resThreeEight.isConfidentSingleMatch)

        // 3. Multiple print variants of the exact same card in the same set (e.g. Ascended Heroes) set isConfidentSingleMatch = true
        val ascNormal = CardCatalogEntity("MEAH-042", "MEAH", "Ascended Heroes", "042", 217, "042/217", "Pikachu", "Common", imageUrl = null, language = "en")
        val ascPokeBall = CardCatalogEntity("MEAH-042-PB", "MEAH", "Ascended Heroes", "042", 217, "042/217", "Pikachu (Poke Ball)", "Common", imageUrl = null, language = "en")
        val ascMasterBall = CardCatalogEntity("MEAH-042-MB", "MEAH", "Ascended Heroes", "042", 217, "042/217", "Pikachu (Master Ball)", "Common", imageUrl = null, language = "en")
        val resVariants = com.example.scanner.CardScannerMatcher.matchByNumber(
            rawText = "ASC EN 042/217",
            catalogCards = listOf(ascNormal, ascPokeBall, ascMasterBall, otherSet198)
        )
        assertEquals(3, resVariants.matches.size)
        assertTrue(resVariants.isConfidentSingleMatch)
    }

    @Test
    fun cardSortUtils_trendSortingOrdersGainsNeutralAndLosses() {
        val gain = com.example.domain.model.ItemPriceTrend(deltaPln = 15.0, deltaPercent = 25.0)
        val smallGain = com.example.domain.model.ItemPriceTrend(deltaPln = 2.0, deltaPercent = 5.0)
        val loss = com.example.domain.model.ItemPriceTrend(deltaPln = -10.0, deltaPercent = -20.0)
        val items = listOf(loss, null, smallGain, gain)

        val desc = items.sortedWith { a, b -> com.example.ui.util.CardSortUtils.compareByTrendDesc(a, b) }
        assertEquals(listOf(gain, smallGain, null, loss), desc)

        val asc = items.sortedWith { a, b -> com.example.ui.util.CardSortUtils.compareByTrendAsc(a, b) }
        assertEquals(listOf(loss, null, smallGain, gain), asc)
    }

    @Test
    fun demoDataGenerator_trendMatchesAnchoredItemHistoryAcrossAllRanges() {
        val avgPln = 120.0
        val lowPln = 95.0
        val avgHoloPln = 210.0
        val lowHoloPln = 175.0
        val manualPln = 150.0
        val history = com.example.domain.model.DemoDataGenerator.itemPriceHistory(
            itemType = "card",
            itemId = "ME01-006",
            avgPln = avgPln,
            lowPln = lowPln,
            avgHoloPln = avgHoloPln,
            lowHoloPln = lowHoloPln,
            manualPln = manualPln,
            eurPlnRate = 4.30
        )
        assertEquals(com.example.domain.model.DemoDataGenerator.DEMO_HISTORY_DAYS, history.size)
        // Last point is anchored exactly to current real prices
        assertEquals(avgPln, history.last().avgPricePln!!, 0.01)
        assertEquals(lowPln, history.last().lowPricePln!!, 0.01)
        assertEquals(avgHoloPln, history.last().avgHoloPricePln!!, 0.01)
        assertEquals(lowHoloPln, history.last().lowHoloPricePln!!, 0.01)
        assertEquals(manualPln, history.last().manualPricePln!!, 0.01)

        val today = java.time.LocalDate.now()
        for (range in com.example.domain.model.ChartRange.entries) {
            val cutoff = when (range) {
                com.example.domain.model.ChartRange.D7 -> today.minusDays(7L).toString()
                com.example.domain.model.ChartRange.D30 -> today.minusDays(30L).toString()
                com.example.domain.model.ChartRange.D90 -> today.minusDays(90L).toString()
                com.example.domain.model.ChartRange.ALL -> "0000-00-00"
            }
            val sliced = history.filter { it.dateKey >= cutoff }
            val expectedAvgPct = ((sliced.last().avgPricePln!! - sliced.first().avgPricePln!!) / sliced.first().avgPricePln!!) * 100.0
            val trendAvg = com.example.domain.model.DemoDataGenerator.trendForItem(
                itemType = "card", itemId = "ME01-006", pricePln = avgPln,
                priceType = com.example.domain.model.CardmarketPriceType.AVG, range = range
            )!!
            assertEquals(expectedAvgPct, trendAvg.deltaPercent, 0.001)

            val expectedHoloLowPct = ((sliced.last().lowHoloPricePln!! - sliced.first().lowHoloPricePln!!) / sliced.first().lowHoloPricePln!!) * 100.0
            val trendHoloLow = com.example.domain.model.DemoDataGenerator.trendForItem(
                itemType = "card", itemId = "ME01-006", pricePln = lowHoloPln,
                priceType = com.example.domain.model.CardmarketPriceType.LOW, range = range, isHolo = true
            )!!
            assertEquals(expectedHoloLowPct, trendHoloLow.deltaPercent, 0.001)

            val expectedManualPct = ((sliced.last().manualPricePln!! - sliced.first().manualPricePln!!) / sliced.first().manualPricePln!!) * 100.0
            val trendManual = com.example.domain.model.DemoDataGenerator.trendForItem(
                itemType = "card", itemId = "ME01-006", pricePln = manualPln,
                priceType = com.example.domain.model.CardmarketPriceType.AVG, range = range, isManual = true
            )!!
            assertEquals(expectedManualPct, trendManual.deltaPercent, 0.001)
        }
    }

    @Test
    fun backupManager_v5OmitsPreferences_preservesCustomSetName_andIgnoresLegacyPreferences() {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val manager = com.example.data.repository.BackupManager(moshi)
        val payload = com.example.data.repository.BackupPayloadDto(
            schemaVersion = 5,
            eurPlnRate = 4.25,
            items = listOf(
                com.example.data.repository.BackupCollectionItemDto(
                    cardId = "custom_card_1",
                    setId = "CUSTOM",
                    setName = "Moje Promo",
                    localId = "001",
                    setCardCount = 0,
                    displayNumber = "001",
                    name = "Pikachu Custom",
                    rarity = "Promo",
                    imageUrl = null,
                    hasNormal = true,
                    hasHolo = true,
                    hasReverse = false,
                    hasFirstEdition = false,
                    trendEur = 10.0,
                    trendHoloEur = 20.0,
                    avgHoloEur = 22.5,
                    manualPricePln = 99.0,
                    variant = "HOLO",
                    condition = "NM",
                    quantity = 2,
                    purchasePricePln = 50.0,
                    addedAt = 123456L,
                    language = "en"
                )
            ),
            customSets = listOf(com.example.data.repository.BackupCustomSetDto("Moje Promo", "en"))
        )

        val json = manager.serialize(payload)
        assertFalse(json.contains("\"preferences\""))
        val restored = manager.deserialize(json)
        assertNotNull(restored)
        assertEquals("Moje Promo", restored!!.items.first().setName)
        assertEquals(22.5, restored.items.first().avgHoloEur!!, 0.001)
        assertEquals("Moje Promo", restored.customSets.first().name)

        // Legacy v4 backup with preferences block still parses cleanly
        val legacyJson = """{"schemaVersion":4,"eurPlnRate":4.3,"items":[],"sealedItems":[],"snapshots":[],"customSets":[],"preferences":{"priceMetricMode":"LOW"}}"""
        val parsedLegacy = manager.deserialize(legacyJson)
        assertNotNull(parsedLegacy)
        assertEquals(4, parsedLegacy!!.schemaVersion)
    }
}
