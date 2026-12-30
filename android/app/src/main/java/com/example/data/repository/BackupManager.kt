package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionItemEntity
import com.example.data.local.PortfolioSnapshotEntity
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedProductEntity
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer
import okio.sink
import okio.source

@JsonClass(generateAdapter = true)
data class BackupCustomSetDto(
    val name: String,
    val language: String = "en"
)

@JsonClass(generateAdapter = true)
data class BackupPayloadDto(
    val schemaVersion: Int = 7,
    val app: String = "PokeVault",
    val exportedAt: Long = System.currentTimeMillis(),
    val eurPlnRate: Double = 4.30,
    val usdPlnRate: Double = 4.10,
    val items: List<BackupCollectionItemDto> = emptyList(),
    val sealedItems: List<BackupSealedItemDto> = emptyList(),
    val snapshots: List<BackupSnapshotDto> = emptyList(),
    val itemSnapshots: List<PriceHistoryItemSnapshotDto> = emptyList(),
    val customSets: List<BackupCustomSetDto> = emptyList()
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
    val category: String = "Pokemon",
    val imageUrl: String?,
    val hasNormal: Boolean,
    val hasHolo: Boolean,
    val hasReverse: Boolean,
    val hasFirstEdition: Boolean,
    val trendEur: Double? = null,
    val trendHoloEur: Double? = null,
    val avg7Eur: Double? = null,
    val avgHoloEur: Double? = null,
    val lowEur: Double? = null,
    val lowHoloEur: Double? = null,
    val manualPricePln: Double? = null,
    val cardmarketProductId: Long? = null,
    val tcgplayerProductId: Long? = null,
    val tcgMarketUsd: Double? = null,
    val tcgMarketHoloUsd: Double? = null,
    val preferredPriceSource: String? = null,
    val variant: String,
    val condition: String,
    val quantity: Int,
    val purchasePricePln: Double,
    val addedAt: Long,
    val language: String = "en",
    val apiCardId: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupSealedItemDto(
    val sealedId: String,
    val setId: String,
    val setName: String,
    val setCode: String,
    val name: String,
    val imageUrl: String?,
    val trendEur: Double? = null,
    val avg7Eur: Double? = null,
    val lowEur: Double? = null,
    val manualPricePln: Double? = null,
    val cardmarketProductId: Long? = null,
    val tcgplayerProductId: Long? = null,
    val tcgMarketUsd: Double? = null,
    val preferredPriceSource: String? = null,
    val condition: String = "NM",
    val quantity: Int = 1,
    val purchasePricePln: Double = 0.0,
    val addedAt: Long = System.currentTimeMillis(),
    val language: String = "en"
)

@JsonClass(generateAdapter = true)
data class BackupSnapshotDto(
    val dateKey: String,
    val totalValuePln: Double,
    val totalValueEur: Double,
    val totalCostPln: Double,
    val eurPlnRate: Double,
    val totalCardsCount: Int,
    val recordedAt: Long,
    val totalValueLowPln: Double? = null,
    val totalValueLowEur: Double? = null,
    val priceSource: String = "CARDMARKET"
)

@JsonClass(generateAdapter = true)
data class PriceHistoryItemSnapshotDto(
    val itemType: String,
    val itemId: String,
    val name: String? = null,
    val setId: String? = null,
    val setName: String? = null,
    val displayNumber: String? = null,
    val language: String? = null,
    val cardmarketProductId: Long? = null,
    val dateKey: String,
    val pricePln: Double,
    val avgPricePln: Double? = null,
    val lowPricePln: Double? = null,
    val avgHoloPricePln: Double? = null,
    val lowHoloPricePln: Double? = null,
    val manualPricePln: Double? = null,
    val eurPlnRate: Double,
    val recordedAt: Long,
    val priceSource: String = "CARDMARKET"
)

@JsonClass(generateAdapter = true)
data class PriceHistoryExportPayloadDto(
    val schemaVersion: Int = 1,
    val app: String = "PokeVault",
    val exportType: String = "full_price_history",
    val exportedAt: Long = System.currentTimeMillis(),
    val eurPlnRate: Double = 4.30,
    val portfolioSnapshots: List<BackupSnapshotDto> = emptyList(),
    val itemSnapshots: List<PriceHistoryItemSnapshotDto> = emptyList()
)

class BackupManager(private val moshi: Moshi) {
    private val adapter = moshi.adapter(BackupPayloadDto::class.java).indent("  ")
    private val snapshotAdapter = moshi.adapter(BackupSnapshotDto::class.java)
    private val historyItemAdapter = moshi.adapter(PriceHistoryItemSnapshotDto::class.java)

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

    /**
     * Streaming JSON writer for full price history exports so even 1,000,000+ snapshot rows
     * export with constant O(1) memory footprint instead of building a massive String in RAM.
     */
    suspend fun writePriceHistoryStreamToUri(
        context: Context,
        uri: Uri,
        eurPlnRate: Double,
        portfolioSnapshots: List<BackupSnapshotDto>,
        itemSnapshots: List<PriceHistoryItemSnapshotDto>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri)
                ?: error("Nie udało się otworzyć strumienia zapisu.")
            out.sink().buffer().use { bufferedSink ->
                JsonWriter.of(bufferedSink).use { writer ->
                    writer.indent = "  "
                    writer.beginObject()
                    writer.name("schemaVersion").value(1)
                    writer.name("app").value("PokeVault")
                    writer.name("exportType").value("full_price_history")
                    writer.name("exportedAt").value(System.currentTimeMillis())
                    writer.name("eurPlnRate").value(eurPlnRate)
                    writer.name("portfolioSnapshots")
                    writer.beginArray()
                    for (snap in portfolioSnapshots) {
                        snapshotAdapter.toJson(writer, snap)
                    }
                    writer.endArray()
                    writer.name("itemSnapshots")
                    writer.beginArray()
                    for (item in itemSnapshots) {
                        historyItemAdapter.toJson(writer, item)
                    }
                    writer.endArray()
                    writer.endObject()
                }
            }
            Unit
        }
    }

    /**
     * Streaming JSON reader for full price history imports. Invokes [onItemBatch] in chunks
     * of [batchSize] to keep memory usage bounded even for multi-year multi-module histories.
     */
    suspend fun readPriceHistoryStreamFromUri(
        context: Context,
        uri: Uri,
        batchSize: Int = 500,
        onPortfolioSnapshot: suspend (BackupSnapshotDto) -> Unit,
        onItemBatch: suspend (List<PriceHistoryItemSnapshotDto>) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Nie udało się odczytać wybranego pliku.")
            var foundAnySection = false
            input.source().buffer().use { bufferedSource ->
                JsonReader.of(bufferedSource).use { reader ->
                    reader.isLenient = true
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "portfolioSnapshots" -> {
                                foundAnySection = true
                                reader.beginArray()
                                while (reader.hasNext()) {
                                    val snap = snapshotAdapter.fromJson(reader)
                                    if (snap != null && snap.dateKey.isNotBlank()) {
                                        onPortfolioSnapshot(snap)
                                    }
                                }
                                reader.endArray()
                            }
                            "itemSnapshots" -> {
                                foundAnySection = true
                                val batch = ArrayList<PriceHistoryItemSnapshotDto>(batchSize)
                                reader.beginArray()
                                while (reader.hasNext()) {
                                    val dto = historyItemAdapter.fromJson(reader)
                                    if (dto != null && dto.itemId.isNotBlank() && dto.dateKey.isNotBlank()) {
                                        batch.add(dto)
                                        if (batch.size >= batchSize) {
                                            onItemBatch(batch)
                                            batch.clear()
                                        }
                                    }
                                }
                                if (batch.isNotEmpty()) {
                                    onItemBatch(batch)
                                    batch.clear()
                                }
                                reader.endArray()
                            }
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                }
            }
            if (!foundAnySection) {
                error("Plik nie zawiera historii cen PokéVault (brak sekcji itemSnapshots / portfolioSnapshots).")
            }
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
    setName = setName.trim().ifEmpty { "Custom" },
    localId = localId,
    setCardCount = setCardCount,
    displayNumber = displayNumber,
    name = name,
    rarity = rarity,
    category = category.ifBlank { "Pokemon" },
    imageUrl = imageUrl,
    hasNormal = hasNormal,
    hasHolo = hasHolo,
    hasReverse = hasReverse,
    hasFirstEdition = hasFirstEdition,
    trendEur = trendEur,
    trendHoloEur = trendHoloEur,
    avg7Eur = avg7Eur,
    avgHoloEur = avgHoloEur,
    lowEur = lowEur,
    lowHoloEur = lowHoloEur,
    manualPricePln = manualPricePln?.takeIf { it > 0.0 },
    priceUpdatedAt = System.currentTimeMillis(),
    language = language.ifBlank { "en" },
    apiCardId = apiCardId,
    cardmarketProductId = cardmarketProductId?.takeIf { it > 0L },
    tcgplayerProductId = tcgplayerProductId?.takeIf { it > 0L },
    tcgMarketUsd = tcgMarketUsd?.takeIf { it > 0.0 },
    tcgMarketHoloUsd = tcgMarketHoloUsd?.takeIf { it > 0.0 },
    preferredPriceSource = preferredPriceSource
)

fun BackupCollectionItemDto.toCollectionEntity(): CollectionItemEntity = CollectionItemEntity(
    cardId = cardId,
    variant = variant,
    condition = condition,
    quantity = quantity,
    purchasePricePln = purchasePricePln,
    addedAt = addedAt
)

fun BackupSealedItemDto.toSealedProductEntity(): SealedProductEntity = SealedProductEntity(
    sealedId = sealedId,
    setId = setId,
    setName = setName.trim().ifEmpty { "Custom" },
    setCode = setCode,
    name = name,
    imageUrl = imageUrl,
    manualPricePln = manualPricePln?.takeIf { it > 0.0 },
    language = language.ifBlank { "en" },
    cardmarketProductId = cardmarketProductId?.takeIf { it > 0L },
    trendEur = trendEur,
    avg7Eur = avg7Eur,
    lowEur = lowEur,
    priceUpdatedAt = System.currentTimeMillis(),
    tcgplayerProductId = tcgplayerProductId?.takeIf { it > 0L },
    tcgMarketUsd = tcgMarketUsd?.takeIf { it > 0.0 },
    preferredPriceSource = preferredPriceSource
)

fun BackupSealedItemDto.toSealedCollectionEntity(): SealedCollectionItemEntity = SealedCollectionItemEntity(
    sealedId = sealedId,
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
    recordedAt = recordedAt,
    totalValueLowPln = totalValueLowPln,
    totalValueLowEur = totalValueLowEur,
    priceSource = priceSource.ifBlank { "CARDMARKET" }
)
