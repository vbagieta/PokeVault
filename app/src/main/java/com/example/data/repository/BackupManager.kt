package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.PortfolioSnapshotEntity
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@JsonClass(generateAdapter = true)
data class BackupPayloadDto(
    val schemaVersion: Int = 1,
    val app: String = "PokeVault",
    val exportedAt: Long = System.currentTimeMillis(),
    val eurPlnRate: Double = 4.30,
    val items: List<BackupCollectionItemDto> = emptyList(),
    val snapshots: List<BackupSnapshotDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BackupCollectionItemDto(
    val cardId: String,
    val setId: String,
    val setName: String,
    val localId: String,
    val setCardCount: Int,
    val displayNumber: String,
    val name: String,
    val rarity: String,
    val imageUrl: String?,
    val hasNormal: Boolean,
    val hasHolo: Boolean,
    val hasReverse: Boolean,
    val hasFirstEdition: Boolean,
    val trendEur: Double?,
    val trendHoloEur: Double?,
    val lowHoloEur: Double? = null,
    val variant: String,
    val condition: String,
    val quantity: Int,
    val purchasePricePln: Double,
    val addedAt: Long,
    val language: String = "en",
    val apiCardId: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupSnapshotDto(
    val dateKey: String,
    val totalValuePln: Double,
    val totalValueEur: Double,
    val totalCostPln: Double,
    val eurPlnRate: Double,
    val totalCardsCount: Int,
    val recordedAt: Long
)

class BackupManager(private val moshi: Moshi) {
    private val adapter = moshi.adapter(BackupPayloadDto::class.java).indent("  ")

    fun serialize(payload: BackupPayloadDto): String = adapter.toJson(payload)

    fun deserialize(json: String): BackupPayloadDto? = runCatching {
        adapter.fromJson(json)
    }.getOrNull()

    suspend fun writeToUri(context: Context, uri: Uri, json: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("Nie udało się otworzyć strumienia zapisu.")
                Unit
            }
        }

    suspend fun readFromUri(context: Context, uri: Uri): Result<BackupPayloadDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Nie udało się odczytać wybranego pliku.")
                deserialize(json) ?: error("Nieprawidłowy format pliku JSON PokéVault.")
            }
        }
}

fun BackupCollectionItemDto.toCatalogEntity(): CardCatalogEntity = CardCatalogEntity(
    cardId = cardId,
    setId = setId,
    setName = setName,
    localId = localId,
    setCardCount = setCardCount,
    displayNumber = displayNumber,
    name = name,
    rarity = rarity,
    imageUrl = imageUrl,
    hasNormal = hasNormal,
    hasHolo = hasHolo,
    hasReverse = hasReverse,
    hasFirstEdition = hasFirstEdition,
    trendEur = trendEur,
    trendHoloEur = trendHoloEur,
    lowHoloEur = lowHoloEur,
    priceUpdatedAt = System.currentTimeMillis(),
    language = language.ifBlank { "en" },
    apiCardId = apiCardId
)

fun BackupCollectionItemDto.toCollectionEntity(): CollectionItemEntity = CollectionItemEntity(
    cardId = cardId,
    variant = variant,
    condition = condition,
    quantity = quantity,
    purchasePricePln = purchasePricePln,
    addedAt = addedAt
)

fun BackupSnapshotDto.toEntity(): PortfolioSnapshotEntity = PortfolioSnapshotEntity(
    dateKey = dateKey,
    totalValuePln = totalValuePln,
    totalValueEur = totalValueEur,
    totalCostPln = totalCostPln,
    eurPlnRate = eurPlnRate,
    totalCardsCount = totalCardsCount,
    recordedAt = recordedAt
)
