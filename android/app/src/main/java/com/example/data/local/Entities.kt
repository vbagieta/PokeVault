package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "sets_cache",
    indices = [Index(value = ["language"])]
)
data class SetEntity(
    @PrimaryKey val setId: String,
    val name: String,
    val logoUrl: String? = null,
    val symbolUrl: String? = null,
    val officialCount: Int = 0,
    val totalCount: Int = 0,
    val releaseDate: String? = null,
    val cardsSynced: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val language: String = "en",
    val apiSetId: String = ""
)

@Entity(
    tableName = "cards_catalog",
    indices = [
        Index(value = ["setId"]),
        Index(value = ["name"]),
        Index(value = ["localId"]),
        Index(value = ["displayNumber"]),
        Index(value = ["language"]),
        Index(value = ["cardmarketProductId"]),
        Index(value = ["tcgplayerProductId"])
    ]
)
data class CardCatalogEntity(
    @PrimaryKey val cardId: String,
    val setId: String,
    val setName: String,
    val localId: String,
    val setCardCount: Int,
    val displayNumber: String,
    val name: String,
    val rarity: String,
    val category: String = "Pokemon",
    val imageUrl: String?,
    val hasNormal: Boolean = true,
    val hasHolo: Boolean = false,
    val hasReverse: Boolean = false,
    val hasFirstEdition: Boolean = false,
    val trendEur: Double? = null,
    val trendHoloEur: Double? = null,
    val avg7Eur: Double? = null,
    val avgHoloEur: Double? = null,
    val lowEur: Double? = null,
    val lowHoloEur: Double? = null,
    val cardmarketUpdated: String? = null,
    val priceUpdatedAt: Long = 0L,
    val manualPricePln: Double? = null,
    val language: String = "en",
    val apiCardId: String = "",
    val cardmarketProductId: Long? = null,
    val tcgplayerProductId: Long? = null,
    val tcgMarketUsd: Double? = null,
    val tcgLowUsd: Double? = null,
    val tcgMarketHoloUsd: Double? = null,
    val tcgLowHoloUsd: Double? = null,
    val preferredPriceSource: String? = null
)

@Entity(
    tableName = "collection_items",
    foreignKeys = [
        ForeignKey(
            entity = CardCatalogEntity::class,
            parentColumns = ["cardId"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["cardId"])]
)
data class CollectionItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cardId: String,
    val variant: String,
    val condition: String,
    val quantity: Int,
    val purchasePricePln: Double = 0.0,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "portfolio_snapshots",
    primaryKeys = ["dateKey", "priceSource"]
)
data class PortfolioSnapshotEntity(
    val dateKey: String,
    val totalValuePln: Double,
    val totalValueEur: Double,
    val totalCostPln: Double,
    val eurPlnRate: Double,
    val totalCardsCount: Int,
    val recordedAt: Long = System.currentTimeMillis(),
    val totalValueLowPln: Double? = null,
    val totalValueLowEur: Double? = null,
    val priceSource: String = "CARDMARKET"
)

@Entity(
    tableName = "item_price_snapshots",
    primaryKeys = ["itemType", "itemId", "dateKey", "priceSource"],
    indices = [
        Index(value = ["itemType", "itemId"]),
        Index(value = ["dateKey"])
    ]
)
data class ItemPriceSnapshotEntity(
    val itemType: String, // "card" or "sealed"
    val itemId: String,
    val dateKey: String,  // yyyy-MM-dd
    val pricePln: Double,
    val eurPlnRate: Double = 4.30,
    val recordedAt: Long = System.currentTimeMillis(),
    val avgPricePln: Double? = null,
    val lowPricePln: Double? = null,
    val avgHoloPricePln: Double? = null,
    val lowHoloPricePln: Double? = null,
    val manualPricePln: Double? = null,
    val priceSource: String = "CARDMARKET"
)

data class CollectionItemWithCard(
    @Embedded val item: CollectionItemEntity,
    @Relation(
        parentColumn = "cardId",
        entityColumn = "cardId"
    )
    val card: CardCatalogEntity
)

@Entity(
    tableName = "sealed_products",
    indices = [
        Index(value = ["setId"]),
        Index(value = ["name"]),
        Index(value = ["setCode"]),
        Index(value = ["cardmarketProductId"]),
        Index(value = ["tcgplayerProductId"])
    ]
)
data class SealedProductEntity(
    @PrimaryKey val sealedId: String,
    val setId: String,
    val setName: String,
    val setCode: String,
    val name: String,
    val imageUrl: String?,
    val manualPricePln: Double? = null,
    val language: String = "en",
    val cardmarketProductId: Long? = null,
    val trendEur: Double? = null,
    val avg7Eur: Double? = null,
    val lowEur: Double? = null,
    val priceUpdatedAt: Long = 0L,
    val tcgplayerProductId: Long? = null,
    val tcgMarketUsd: Double? = null,
    val tcgLowUsd: Double? = null,
    val preferredPriceSource: String? = null
)

@Entity(
    tableName = "sealed_collection_items",
    foreignKeys = [
        ForeignKey(
            entity = SealedProductEntity::class,
            parentColumns = ["sealedId"],
            childColumns = ["sealedId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sealedId"])]
)
data class SealedCollectionItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sealedId: String,
    val condition: String = "NM",
    val quantity: Int = 1,
    val purchasePricePln: Double = 0.0,
    val addedAt: Long = System.currentTimeMillis()
)

data class SealedCollectionItemWithProduct(
    @Embedded val item: SealedCollectionItemEntity,
    @Relation(
        parentColumn = "sealedId",
        entityColumn = "sealedId"
    )
    val sealed: SealedProductEntity
)
