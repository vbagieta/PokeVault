package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SetDao {
    @Query(
        """
        SELECT * FROM sets_cache
        ORDER BY CASE WHEN releaseDate IS NULL OR releaseDate = '' THEN 1 ELSE 0 END ASC,
                 releaseDate DESC,
                 name ASC
        """
    )
    fun observeAllSets(): Flow<List<SetEntity>>

    @Query("SELECT COUNT(*) FROM sets_cache")
    fun observeSetCount(): Flow<Int>

    @Query("SELECT * FROM sets_cache")
    suspend fun getAllSetsOnce(): List<SetEntity>

    @Query("SELECT setId FROM sets_cache")
    suspend fun getAllSetIdsOnce(): List<String>

    @Query("SELECT * FROM sets_cache WHERE language = :language")
    suspend fun getSetsByApiLanguageOnce(language: String): List<SetEntity>

    @Upsert
    suspend fun upsertSets(sets: List<SetEntity>)

    @Query("DELETE FROM sets_cache WHERE setId IN (:setIds)")
    suspend fun deleteSetsByIds(setIds: List<String>)

    @Query("DELETE FROM sets_cache")
    suspend fun clearSets()
}

@Dao
interface CardCatalogDao {
    @Query(
        """
        SELECT * FROM cards_catalog
        WHERE language IN (:languages)
          AND (:setId IS NULL OR setId = :setId)
          AND setId IN (SELECT setId FROM sets_cache)
          AND (
            :query = ''
            OR LOWER(name) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(displayNumber) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(localId) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(apiCardId) LIKE '%' || LOWER(:query) || '%'
            OR (:altQuery != '' AND (
                LOWER(displayNumber) LIKE '%' || LOWER(:altQuery) || '%'
                OR LOWER(localId) = LOWER(:altQuery)
            ))
            OR (:localOnly != '' AND setCardCount = 0 AND (
                LOWER(localId) = LOWER(:localOnly)
                OR (:altLocalOnly != '' AND LOWER(localId) = LOWER(:altLocalOnly))
            ))
          )
        ORDER BY
          CASE WHEN LOWER(displayNumber) = LOWER(:query) THEN 0
               WHEN :altQuery != '' AND LOWER(displayNumber) = LOWER(:altQuery) THEN 0
               WHEN LOWER(localId) = LOWER(:query) THEN 1
               WHEN :altQuery != '' AND LOWER(localId) = LOWER(:altQuery) THEN 1
               WHEN LOWER(name) = LOWER(:query) THEN 1
               WHEN LOWER(name) LIKE LOWER(:query) || '%' THEN 2
               ELSE 3 END,
          setName ASC,
          LENGTH(localId) ASC,
          localId ASC
        LIMIT 600
        """
    )
    fun searchCards(
        query: String,
        setId: String? = null,
        languages: List<String> = listOf("en"),
        altQuery: String = "",
        localOnly: String = "",
        altLocalOnly: String = ""
    ): Flow<List<CardCatalogEntity>>

    @Query("SELECT cardId FROM cards_catalog")
    suspend fun getAllCardIdsOnce(): List<String>

    @Query("SELECT * FROM cards_catalog")
    suspend fun getAllCardsOnce(): List<CardCatalogEntity>

    @Query("SELECT * FROM cards_catalog WHERE cardId IN (:cardIds)")
    suspend fun getCardsByIdsOnce(cardIds: List<String>): List<CardCatalogEntity>

    @Query("SELECT * FROM cards_catalog WHERE cardId = :cardId LIMIT 1")
    suspend fun getCardById(cardId: String): CardCatalogEntity?

    @Query(
        """
        SELECT setId AS setId,
               COUNT(DISTINCT CASE
                   WHEN displayNumber != '' AND displayNumber != '—' THEN LOWER(TRIM(displayNumber))
                   WHEN localId != '' THEN LOWER(TRIM(localId))
                   ELSE cardId
               END) AS totalCount
        FROM cards_catalog
        WHERE :hideUnmapped = 0
           OR (cardmarketProductId IS NOT NULL AND cardmarketProductId > 0)
           OR (tcgplayerProductId IS NOT NULL AND tcgplayerProductId > 0)
        GROUP BY setId
        """
    )
    fun observeSetCatalogCounts(hideUnmapped: Boolean = false): Flow<List<SetCatalogCountTuple>>

    @Query("SELECT * FROM cards_catalog WHERE language IN (:languages)")
    suspend fun getCardsByLanguagesOnce(languages: List<String>): List<CardCatalogEntity>

    @Query("UPDATE cards_catalog SET setName = :newSetName, language = :newLanguage WHERE setId = 'CUSTOM' AND LOWER(setName) = LOWER(:oldSetName)")
    suspend fun updateCustomCardsSetMeta(oldSetName: String, newSetName: String, newLanguage: String)

    @Query("SELECT * FROM cards_catalog WHERE setId = :setId")
    suspend fun getCardsBySetIdOnce(setId: String): List<CardCatalogEntity>

    @Query("SELECT cardId FROM cards_catalog WHERE setId IN (:setIds)")
    suspend fun getCardIdsBySetIdsOnce(setIds: List<String>): List<String>

    @Query("SELECT * FROM cards_catalog WHERE setId = :setId ORDER BY LENGTH(localId) ASC, localId ASC")
    fun observeCardsBySetId(setId: String): Flow<List<CardCatalogEntity>>

    @Query(
        """
        SELECT * FROM cards_catalog
        WHERE language IN (:languages)
          AND (
            LOWER(displayNumber) IN (:fullCandidates)
            OR LOWER(localId) IN (:localCandidates)
          )
        LIMIT 80
        """
    )
    suspend fun findByOcrCodeCandidates(
        fullCandidates: List<String>,
        localCandidates: List<String>,
        languages: List<String> = listOf("en")
    ): List<CardCatalogEntity>

    @Query(
        """
        SELECT * FROM cards_catalog
        WHERE language IN (:languages)
          AND LOWER(name) LIKE '%' || LOWER(:nameToken) || '%'
        LIMIT 25
        """
    )
    suspend fun findByNameSnippetOnce(
        nameToken: String,
        languages: List<String> = listOf("en")
    ): List<CardCatalogEntity>

    @Upsert
    suspend fun upsertCards(cards: List<CardCatalogEntity>)

    @Upsert
    suspend fun upsertCard(card: CardCatalogEntity)

    @Query(
        """
        UPDATE cards_catalog
        SET trendEur = :trendEur,
            trendHoloEur = :trendHoloEur,
            avg7Eur = :avg7Eur,
            avgHoloEur = :avgHoloEur,
            lowEur = :lowEur,
            lowHoloEur = :lowHoloEur,
            cardmarketUpdated = :cardmarketUpdated,
            priceUpdatedAt = :priceUpdatedAt
        WHERE cardId = :cardId
        """
    )
    suspend fun updateCardPricing(
        cardId: String,
        trendEur: Double?,
        trendHoloEur: Double?,
        avg7Eur: Double?,
        avgHoloEur: Double?,
        lowEur: Double?,
        lowHoloEur: Double?,
        cardmarketUpdated: String?,
        priceUpdatedAt: Long
    )

    @Query("UPDATE cards_catalog SET manualPricePln = :manualPricePln WHERE cardId = :cardId")
    suspend fun updateManualPricePln(cardId: String, manualPricePln: Double?)

    @Query("UPDATE cards_catalog SET preferredPriceSource = :preferredSource WHERE cardId = :cardId")
    suspend fun updatePreferredPriceSource(cardId: String, preferredSource: String?)

    @Query("SELECT DISTINCT tcgplayerProductId FROM cards_catalog WHERE tcgplayerProductId IS NOT NULL AND tcgplayerProductId > 0")
    suspend fun getAllTcgplayerProductIdsOnce(): List<Long>

    @Query("SELECT * FROM cards_catalog WHERE tcgplayerProductId = :tcgplayerId")
    suspend fun getCardsByTcgplayerIdOnce(tcgplayerId: Long): List<CardCatalogEntity>

    @Query(
        """
        SELECT DISTINCT tcgplayerProductId FROM cards_catalog
        WHERE tcgplayerProductId IS NOT NULL AND tcgplayerProductId > 0
          AND (cardmarketProductId IS NULL OR cardmarketProductId <= 0)
        """
    )
    suspend fun getUnmappedCmCardTcgplayerIdsOnce(): List<Long>

    @Query(
        """
        UPDATE cards_catalog
        SET tcgMarketUsd = COALESCE(:marketUsd, tcgMarketUsd),
            tcgLowUsd = COALESCE(:lowUsd, tcgLowUsd),
            tcgMarketHoloUsd = COALESCE(:marketHoloUsd, tcgMarketHoloUsd),
            tcgLowHoloUsd = COALESCE(:lowHoloUsd, tcgLowHoloUsd),
            priceUpdatedAt = CASE WHEN :priceUpdatedAt > priceUpdatedAt THEN :priceUpdatedAt ELSE priceUpdatedAt END
        WHERE tcgplayerProductId = :tcgplayerId
        """
    )
    suspend fun updateCardTcgPricingByTcgplayerId(
        tcgplayerId: Long,
        marketUsd: Double?,
        lowUsd: Double?,
        marketHoloUsd: Double?,
        lowHoloUsd: Double?,
        priceUpdatedAt: Long
    )

    @Query(
        """
        DELETE FROM cards_catalog
        WHERE cardId IN (:cardIds)
          AND cardId NOT IN (SELECT DISTINCT cardId FROM collection_items)
        """
    )
    suspend fun deleteUnownedCardsByIds(cardIds: List<String>)

    @Query("DELETE FROM cards_catalog")
    suspend fun clearCatalog()

    @Query("SELECT DISTINCT rarity FROM cards_catalog WHERE rarity != ''")
    fun observeDistinctRarities(): Flow<List<String>>

    @Query("SELECT DISTINCT cardmarketProductId FROM cards_catalog WHERE cardmarketProductId IS NOT NULL")
    suspend fun getAllCardmarketProductIdsOnce(): List<Long>

    @Query("SELECT * FROM cards_catalog WHERE cardmarketProductId IS NOT NULL")
    suspend fun getAllCardsWithProductIdOnce(): List<CardCatalogEntity>

    @Query(
        """
        SELECT * FROM cards_catalog
        WHERE trendEur IS NOT NULL OR trendHoloEur IS NOT NULL
           OR avg7Eur IS NOT NULL OR avgHoloEur IS NOT NULL
           OR lowEur IS NOT NULL OR lowHoloEur IS NOT NULL
           OR tcgMarketUsd IS NOT NULL OR tcgLowUsd IS NOT NULL
           OR tcgMarketHoloUsd IS NOT NULL OR tcgLowHoloUsd IS NOT NULL
           OR manualPricePln IS NOT NULL
        """
    )
    suspend fun getAllPricedCardsOnce(): List<CardCatalogEntity>

    @Query(
        """
        UPDATE cards_catalog
        SET cardmarketProductId = :productId,
            trendEur = COALESCE(:trendEur, trendEur),
            trendHoloEur = COALESCE(:trendHoloEur, trendHoloEur),
            avg7Eur = COALESCE(:avg7Eur, avg7Eur),
            avgHoloEur = COALESCE(:avgHoloEur, avgHoloEur),
            lowEur = COALESCE(:lowEur, lowEur),
            lowHoloEur = COALESCE(:lowHoloEur, lowHoloEur),
            cardmarketUpdated = COALESCE(:cardmarketUpdated, cardmarketUpdated),
            priceUpdatedAt = CASE WHEN :priceUpdatedAt > priceUpdatedAt THEN :priceUpdatedAt ELSE priceUpdatedAt END
        WHERE cardId = :cardId
        """
    )
    suspend fun updateCardProductIdAndPricing(
        cardId: String,
        productId: Long,
        trendEur: Double?,
        trendHoloEur: Double?,
        avg7Eur: Double?,
        avgHoloEur: Double?,
        lowEur: Double?,
        lowHoloEur: Double?,
        cardmarketUpdated: String?,
        priceUpdatedAt: Long
    )

    @Query(
        """
        UPDATE cards_catalog
        SET trendEur = :trendEur,
            trendHoloEur = :trendHoloEur,
            avg7Eur = :avg7Eur,
            avgHoloEur = :avgHoloEur,
            lowEur = :lowEur,
            lowHoloEur = :lowHoloEur,
            cardmarketUpdated = :cardmarketUpdated,
            priceUpdatedAt = :priceUpdatedAt
        WHERE cardmarketProductId = :productId
        """
    )
    suspend fun updateCardPricingByProductId(
        productId: Long,
        trendEur: Double?,
        trendHoloEur: Double?,
        avg7Eur: Double?,
        avgHoloEur: Double?,
        lowEur: Double?,
        lowHoloEur: Double?,
        cardmarketUpdated: String?,
        priceUpdatedAt: Long
    )
}

data class SetCatalogCountTuple(
    val setId: String,
    val totalCount: Int
)

data class SetOwnedCountTuple(
    val setId: String,
    val uniqueOwnedCount: Int,
    val totalCopies: Int
)

@Dao
interface CollectionDao {
    @Transaction
    @Query(
        """
        SELECT ci.* FROM collection_items ci
        INNER JOIN cards_catalog c ON c.cardId = ci.cardId
        ORDER BY ci.addedAt DESC
        """
    )
    fun observeCollectionWithCards(): Flow<List<CollectionItemWithCard>>

    @Query(
        """
        SELECT c.setId AS setId,
               COUNT(DISTINCT CASE
                   WHEN c.displayNumber != '' AND c.displayNumber != '—' THEN LOWER(TRIM(c.displayNumber))
                   WHEN c.localId != '' THEN LOWER(TRIM(c.localId))
                   ELSE c.cardId
               END) AS uniqueOwnedCount,
               COALESCE(SUM(ci.quantity), 0) AS totalCopies
        FROM collection_items ci
        INNER JOIN cards_catalog c ON c.cardId = ci.cardId
        WHERE :hideUnmapped = 0
           OR (c.cardmarketProductId IS NOT NULL AND c.cardmarketProductId > 0)
           OR (c.tcgplayerProductId IS NOT NULL AND c.tcgplayerProductId > 0)
        GROUP BY c.setId
        """
    )
    fun observeSetOwnedCounts(hideUnmapped: Boolean = false): Flow<List<SetOwnedCountTuple>>

    @Transaction
    @Query("SELECT * FROM collection_items")
    suspend fun getCollectionWithCardsOnce(): List<CollectionItemWithCard>

    @Query("SELECT DISTINCT cardId FROM collection_items")
    suspend fun getOwnedCardIds(): List<String>

    @Query("SELECT * FROM collection_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: Long): CollectionItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: CollectionItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<CollectionItemEntity>)

    @Update
    suspend fun updateItem(item: CollectionItemEntity)

    @Query("DELETE FROM collection_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)

    @Query("DELETE FROM collection_items")
    suspend fun clearCollection()
}

@Dao
interface SnapshotDao {
    @Query("SELECT * FROM portfolio_snapshots ORDER BY dateKey ASC")
    fun observeAllSnapshots(): Flow<List<PortfolioSnapshotEntity>>

    @Query("SELECT * FROM portfolio_snapshots WHERE priceSource = :priceSource ORDER BY dateKey ASC")
    fun observeSnapshotsForSource(priceSource: String): Flow<List<PortfolioSnapshotEntity>>

    @Query("SELECT * FROM portfolio_snapshots ORDER BY dateKey ASC")
    suspend fun getAllSnapshotsOnce(): List<PortfolioSnapshotEntity>

    @Query("SELECT * FROM portfolio_snapshots WHERE priceSource = :priceSource ORDER BY dateKey ASC")
    suspend fun getSnapshotsForSourceOnce(priceSource: String): List<PortfolioSnapshotEntity>

    @Upsert
    suspend fun upsertSnapshot(snapshot: PortfolioSnapshotEntity)

    @Upsert
    suspend fun upsertSnapshots(snapshots: List<PortfolioSnapshotEntity>)

    @Query("DELETE FROM portfolio_snapshots WHERE dateKey = :dateKey")
    suspend fun deleteSnapshotByDateKey(dateKey: String)

    @Query("DELETE FROM portfolio_snapshots")
    suspend fun clearSnapshots()
}

data class SnapshotDateCount(
    val itemType: String,
    val dateKey: String,
    val cnt: Int
)

@Dao
interface ItemPriceSnapshotDao {
    @Query(
        """
        SELECT itemType, dateKey, COUNT(*) AS cnt
        FROM item_price_snapshots
        WHERE priceSource = :priceSource
        GROUP BY itemType, dateKey
        """
    )
    suspend fun getDateCountsForSourceOnce(
        priceSource: String = "CARDMARKET"
    ): List<SnapshotDateCount>

    @Query(
        """
        SELECT itemId FROM item_price_snapshots
        WHERE itemType = :itemType AND dateKey = :dateKey AND priceSource = :priceSource
        """
    )
    suspend fun getExistingItemIdsForDateOnce(
        itemType: String,
        dateKey: String,
        priceSource: String = "CARDMARKET"
    ): List<String>

    @Query(
        """
        SELECT * FROM item_price_snapshots
        WHERE itemType = :itemType AND dateKey = :dateKey AND priceSource = :priceSource
          AND itemId IN (:itemIds)
        """
    )
    suspend fun getSnapshotsForItemsOnDateOnce(
        itemType: String,
        dateKey: String,
        itemIds: List<String>,
        priceSource: String = "CARDMARKET"
    ): List<ItemPriceSnapshotEntity>
    @Query(
        """
        SELECT * FROM item_price_snapshots
        WHERE itemType = :itemType AND itemId = :itemId
        ORDER BY dateKey ASC
        """
    )
    fun observePriceHistory(itemType: String, itemId: String): Flow<List<ItemPriceSnapshotEntity>>

    @Query(
        """
        SELECT * FROM item_price_snapshots
        WHERE itemType = :itemType AND itemId = :itemId AND priceSource = :priceSource
        ORDER BY dateKey ASC
        """
    )
    fun observePriceHistoryForSource(
        itemType: String,
        itemId: String,
        priceSource: String
    ): Flow<List<ItemPriceSnapshotEntity>>

    @Query("SELECT COUNT(*) || ':' || COALESCE(MAX(recordedAt), 0) FROM item_price_snapshots")
    fun observeSnapshotSignature(): Flow<String>

    @Query("SELECT * FROM item_price_snapshots ORDER BY dateKey ASC, itemType ASC, itemId ASC")
    suspend fun getAllSnapshotsOnce(): List<ItemPriceSnapshotEntity>

    @Query(
        """
        SELECT DISTINCT dateKey FROM item_price_snapshots
        WHERE itemType = :itemType AND itemId IN (:itemIds) AND priceSource = :priceSource
        """
    )
    suspend fun getExistingDatesForItemsOnce(
        itemType: String,
        itemIds: List<String>,
        priceSource: String = "CARDMARKET"
    ): List<String>

    @Query(
        """
        SELECT s.* FROM item_price_snapshots s
        INNER JOIN (
            SELECT itemType, itemId, priceSource, MIN(dateKey) AS minDate, MAX(dateKey) AS maxDate
            FROM item_price_snapshots
            WHERE dateKey >= :cutoffDateKey
            GROUP BY itemType, itemId, priceSource
            HAVING minDate < maxDate
        ) b ON s.itemType = b.itemType AND s.itemId = b.itemId AND s.priceSource = b.priceSource
           AND (s.dateKey = b.minDate OR s.dateKey = b.maxDate)
        ORDER BY s.dateKey DESC
        """
    )
    suspend fun getBoundarySnapshotsSinceDateOnce(cutoffDateKey: String): List<ItemPriceSnapshotEntity>

    @Upsert
    suspend fun upsert(snapshot: ItemPriceSnapshotEntity)

    @Upsert
    suspend fun upsertAll(snapshots: List<ItemPriceSnapshotEntity>)

    @Query("DELETE FROM item_price_snapshots")
    suspend fun clearAll()
}

@Dao
interface SealedProductDao {
    @Query("UPDATE sealed_products SET setName = :newSetName, language = :newLanguage WHERE setId = 'CUSTOM' AND LOWER(setName) = LOWER(:oldSetName)")
    suspend fun updateCustomSealedSetMeta(oldSetName: String, newSetName: String, newLanguage: String)

    @Query("SELECT * FROM sealed_products WHERE setId = :setId ORDER BY name ASC")
    fun observeSealedBySetId(setId: String): Flow<List<SealedProductEntity>>

    @Query(
        """
        SELECT * FROM sealed_products
        WHERE language IN (:languages)
          AND (:setId IS NULL OR setId = :setId)
          AND setId IN (SELECT setId FROM sets_cache)
          AND (
            :query = ''
            OR LOWER(name) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(setName) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(setCode) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(sealedId) LIKE '%' || LOWER(:query) || '%'
          )
        ORDER BY
          CASE WHEN LOWER(name) = LOWER(:query) THEN 0
               WHEN LOWER(name) LIKE LOWER(:query) || '%' THEN 1
               WHEN LOWER(setCode) = LOWER(:query) THEN 1
               ELSE 2 END,
          setName ASC,
          name ASC
        LIMIT 200
        """
    )
    fun searchSealedProducts(
        query: String,
        setId: String? = null,
        languages: List<String> = listOf("en")
    ): Flow<List<SealedProductEntity>>

    @Query("SELECT sealedId FROM sealed_products")
    suspend fun getAllSealedIdsOnce(): List<String>

    @Upsert
    suspend fun upsertSealedProducts(items: List<SealedProductEntity>)

    @Upsert
    suspend fun upsertSealedProduct(item: SealedProductEntity)

    @Query("UPDATE sealed_products SET manualPricePln = :manualPricePln WHERE sealedId = :sealedId")
    suspend fun updateManualPricePln(sealedId: String, manualPricePln: Double?)

    @Query("UPDATE sealed_products SET preferredPriceSource = :preferredSource WHERE sealedId = :sealedId")
    suspend fun updatePreferredPriceSource(sealedId: String, preferredSource: String?)

    @Query("SELECT DISTINCT tcgplayerProductId FROM sealed_products WHERE tcgplayerProductId IS NOT NULL AND tcgplayerProductId > 0")
    suspend fun getAllSealedTcgplayerProductIdsOnce(): List<Long>

    @Query("SELECT * FROM sealed_products WHERE tcgplayerProductId = :tcgplayerId")
    suspend fun getSealedByTcgplayerIdOnce(tcgplayerId: Long): List<SealedProductEntity>

    @Query(
        """
        SELECT DISTINCT tcgplayerProductId FROM sealed_products
        WHERE tcgplayerProductId IS NOT NULL AND tcgplayerProductId > 0
          AND (cardmarketProductId IS NULL OR cardmarketProductId <= 0)
        """
    )
    suspend fun getUnmappedCmSealedTcgplayerIdsOnce(): List<Long>

    @Query(
        """
        UPDATE sealed_products
        SET tcgMarketUsd = COALESCE(:marketUsd, tcgMarketUsd),
            tcgLowUsd = COALESCE(:lowUsd, tcgLowUsd),
            priceUpdatedAt = CASE WHEN :priceUpdatedAt > priceUpdatedAt THEN :priceUpdatedAt ELSE priceUpdatedAt END
        WHERE tcgplayerProductId = :tcgplayerId
        """
    )
    suspend fun updateSealedTcgPricingByTcgplayerId(
        tcgplayerId: Long,
        marketUsd: Double?,
        lowUsd: Double?,
        priceUpdatedAt: Long
    )

    @Query(
        """
        DELETE FROM sealed_products
        WHERE sealedId IN (:sealedIds)
          AND sealedId NOT IN (SELECT DISTINCT sealedId FROM sealed_collection_items)
        """
    )
    suspend fun deleteSealedByIds(sealedIds: List<String>)

    @Query("SELECT sealedId FROM sealed_products WHERE setId IN (:setIds)")
    suspend fun getSealedIdsBySetIdsOnce(setIds: List<String>): List<String>

    @Query("SELECT * FROM sealed_products WHERE sealedId IN (:sealedIds)")
    suspend fun getSealedByIdsOnce(sealedIds: List<String>): List<SealedProductEntity>

    @Query("DELETE FROM sealed_products")
    suspend fun clearSealedProducts()

    @Query("SELECT DISTINCT cardmarketProductId FROM sealed_products WHERE cardmarketProductId IS NOT NULL")
    suspend fun getAllSealedProductIdsOnce(): List<Long>

    @Query("SELECT * FROM sealed_products WHERE cardmarketProductId IS NOT NULL")
    suspend fun getAllSealedWithProductIdOnce(): List<SealedProductEntity>

    @Query("SELECT * FROM sealed_products")
    suspend fun getAllSealedOnce(): List<SealedProductEntity>

    @Query(
        """
        SELECT * FROM sealed_products
        WHERE trendEur IS NOT NULL OR avg7Eur IS NOT NULL
           OR lowEur IS NOT NULL
           OR tcgMarketUsd IS NOT NULL OR tcgLowUsd IS NOT NULL
           OR manualPricePln IS NOT NULL
        """
    )
    suspend fun getAllPricedSealedOnce(): List<SealedProductEntity>

    @Query(
        """
        UPDATE sealed_products
        SET cardmarketProductId = :productId,
            trendEur = COALESCE(:trendEur, trendEur),
            avg7Eur = COALESCE(:avg7Eur, avg7Eur),
            lowEur = COALESCE(:lowEur, lowEur),
            priceUpdatedAt = CASE WHEN :priceUpdatedAt > priceUpdatedAt THEN :priceUpdatedAt ELSE priceUpdatedAt END
        WHERE sealedId = :sealedId
        """
    )
    suspend fun updateSealedProductIdAndPricing(
        sealedId: String,
        productId: Long,
        trendEur: Double?,
        avg7Eur: Double?,
        lowEur: Double?,
        priceUpdatedAt: Long
    )

    @Query(
        """
        UPDATE sealed_products
        SET trendEur = :trendEur,
            avg7Eur = :avg7Eur,
            lowEur = :lowEur,
            priceUpdatedAt = :priceUpdatedAt
        WHERE cardmarketProductId = :productId
        """
    )
    suspend fun updateSealedPricingByProductId(
        productId: Long,
        trendEur: Double?,
        avg7Eur: Double?,
        lowEur: Double?,
        priceUpdatedAt: Long
    )
}

@Dao
interface SealedCollectionDao {
    @Transaction
    @Query(
        """
        SELECT sci.* FROM sealed_collection_items sci
        INNER JOIN sealed_products sp ON sp.sealedId = sci.sealedId
        ORDER BY sci.addedAt DESC
        """
    )
    fun observeSealedCollectionWithProducts(): Flow<List<SealedCollectionItemWithProduct>>

    @Transaction
    @Query("SELECT * FROM sealed_collection_items")
    suspend fun getSealedCollectionWithProductsOnce(): List<SealedCollectionItemWithProduct>

    @Query("SELECT DISTINCT sealedId FROM sealed_collection_items")
    suspend fun getOwnedSealedIds(): List<String>

    @Query("SELECT * FROM sealed_collection_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: Long): SealedCollectionItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: SealedCollectionItemEntity): Long

    @Update
    suspend fun updateItem(item: SealedCollectionItemEntity)

    @Query("DELETE FROM sealed_collection_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)

    @Query("DELETE FROM sealed_collection_items")
    suspend fun clearSealedCollection()
}
