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
        Index(value = ["language"])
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
    val lowEur: Double? = null,
    val lowHoloEur: Double? = null,
    val cardmarketUpdated: String? = null,
    val priceUpdatedAt: Long = 0L,
    val language: String = "en",
    val apiCardId: String = ""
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

@Entity(tableName = "portfolio_snapshots")
data class PortfolioSnapshotEntity(
    @PrimaryKey val dateKey: String,
    val totalValuePln: Double,
    val totalValueEur: Double,
    val totalCostPln: Double,
    val eurPlnRate: Double,
    val totalCardsCount: Int,
    val recordedAt: Long = System.currentTimeMillis()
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
    indices = [Index(value = ["setId"])]
)
data class SealedProductEntity(
    @PrimaryKey val sealedId: String,
    val setId: String,
    val setName: String,
    val setCode: String,
    val name: String,
    val imageUrl: String?,
    val language: String = "en"
)
