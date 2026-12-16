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
            // ZH set is skipped, EN and JP are imported
            assertEquals(2, parsed.sets.size)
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
}
