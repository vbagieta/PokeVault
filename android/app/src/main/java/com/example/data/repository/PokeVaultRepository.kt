package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.CardCatalogDao
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionDao
import com.example.data.local.CollectionItemEntity
import com.example.data.local.CollectionItemWithCard
import com.example.data.local.ItemPriceSnapshotDao
import com.example.data.local.ItemPriceSnapshotEntity
import com.example.data.local.PokeVaultDatabase
import com.example.data.local.PortfolioSnapshotEntity
import com.example.data.local.SealedCollectionDao
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedCollectionItemWithProduct
import com.example.data.local.CustomSetEntry
import com.example.data.local.SealedProductDao
import com.example.data.local.SealedProductEntity
import com.example.data.local.SetCatalogCountTuple
import com.example.data.local.SetDao
import com.example.data.local.SetEntity
import com.example.data.local.SetOwnedCountTuple
import com.example.data.local.SnapshotDao
import com.example.data.local.VaultPreferences
import com.example.data.local.VaultPrefsSnapshot
import com.example.data.remote.CardmarketPriceGuideClient
import com.example.data.source.DatabaseImportStats
import com.example.data.source.DatabaseZipImporter
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.ChartPoint
import com.example.domain.model.CollectionEntryDetail
import com.example.domain.model.DemoDataGenerator
import com.example.domain.model.FinishBreakdownItem
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.GroupedCollectionSealed
import com.example.domain.model.ItemPriceTrend
import com.example.domain.model.MarketPriceSource
import com.example.domain.model.OcrMatchResolution
import com.example.domain.model.PhysicalSetFilter
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.RarityBreakdownItem
import com.example.domain.model.buildCardSearchQueryParts
import com.example.domain.model.cardLanguage
import com.example.domain.model.cardNumberGroupKey
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.effectiveMarketPriceEur
import com.example.domain.model.effectiveTcgplayerPriceUsd
import com.example.domain.model.effectiveUnitPricePln
import com.example.domain.model.resolveEffectivePriceSource
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.rarityDisplayPriority
import com.example.domain.model.sortedPrintVariants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

data class PriceSyncStats(
    val checkedCount: Int,
    val pricedCount: Int,
    val eurPlnRate: Double
)

data class PriceHistoryImportStats(
    val importedItemSnapshots: Int,
    val importedPortfolioSnapshots: Int,
    val updatedPortfolioDays: Int
)

class PokeVaultRepository(
    private val setDao: SetDao,
    private val cardCatalogDao: CardCatalogDao,
    private val sealedProductDao: SealedProductDao,
    private val collectionDao: CollectionDao,
    private val snapshotDao: SnapshotDao,
    private val preferences: VaultPreferences,
    private val zipImporter: DatabaseZipImporter,
    private val backupManager: BackupManager,
    private val sealedCollectionDao: SealedCollectionDao? = null,
    private val itemPriceSnapshotDao: ItemPriceSnapshotDao? = null,
    private val priceClient: CardmarketPriceGuideClient? = null,
    private val database: PokeVaultDatabase? = null,
    private val tcgplayerPriceClient: com.example.data.remote.TcgplayerPriceClient = com.example.data.remote.TcgplayerPriceClient(),
    private val cardmarketHistoryClient: com.example.data.remote.CardmarketHistoryClient = com.example.data.remote.CardmarketHistoryClient()
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cmHistorySyncMutex = kotlinx.coroutines.sync.Mutex()
    private val snapshotMutex = kotlinx.coroutines.sync.Mutex()

    private val _emptySpotlightCard = MutableStateFlow<CardCatalogEntity?>(null)
    val emptySpotlightCard: StateFlow<CardCatalogEntity?> = _emptySpotlightCard.asStateFlow()
    private val spotlightPickInFlight = AtomicBoolean(false)

    val prefsFlow: Flow<VaultPrefsSnapshot> = preferences.prefsFlow

    val isDatabaseReady: Flow<Boolean> = combine(
        preferences.prefsFlow.map { it.databaseImported }.distinctUntilChanged(),
        setDao.observeSetCount().map { it > 0 }.distinctUntilChanged()
    ) { markedImported, hasSets ->
        markedImported && hasSets
    }.distinctUntilChanged()

    init {
        repoScope.launch {
            ensureTodaySnapshotIfHasCards()
            ensureEmptySpotlightCardPicked()
            syncItemLanguagesFromSets()
            runDailySnapshotIfDue()
            syncHistoricalCardmarketPricesForCollection()
        }
    }

    suspend fun importDatabaseZip(context: Context, uri: Uri): Result<DatabaseImportStats> {
        val result = zipImporter.importFromUri(context, uri)
        result.onSuccess { stats ->
            preferences.markDatabaseImported(
                importedAtMillis = stats.importedAtMillis,
                setsCount = stats.setsCount,
                cardsCount = stats.cardsCount,
                sealedCount = stats.sealedCount
            )
            _emptySpotlightCard.value = null
            ensureEmptySpotlightCardPicked()
            healOwnedCardsMetadataFromCatalog()
            ensureTodaySnapshotIfHasCards()
            repoScope.launch {
                syncCollectionPricesAndRecordSnapshot(forceAll = true)
            }
        }
        return result
    }

    suspend fun importModuleZip(
        context: Context,
        uri: Uri,
        sha256: String = "",
        syncPricesAfter: Boolean = true
    ): Result<com.example.data.source.ModuleImportStats> {
        val prevMap = preferences.getSnapshot().installedModules
            .associate { it.moduleId to it.setIds }
        val result = zipImporter.importModuleFromUri(context, uri, prevMap)
        result.onSuccess { stats ->
            preferences.upsertInstalledModule(
                com.example.data.local.InstalledModuleMeta(
                    moduleId = stats.moduleId,
                    eraLabel = stats.eraLabel,
                    builtAt = stats.builtAt,
                    schemaVersion = stats.schemaVersion,
                    setsCount = stats.setsCount,
                    cardsCount = stats.cardsCount,
                    sealedCount = stats.sealedCount,
                    setIds = stats.setIds,
                    importedAtMillis = stats.importedAtMillis,
                    sha256 = sha256
                )
            )
            _emptySpotlightCard.value = null
            ensureEmptySpotlightCardPicked()
            healOwnedCardsMetadataFromCatalog()
            ensureTodaySnapshotIfHasCards()
            if (syncPricesAfter) {
                repoScope.launch {
                    syncCollectionPricesAndRecordSnapshot(forceAll = true)
                }
            }
        }
        return result
    }

    suspend fun getCardsForScanner(): List<CardCatalogEntity> = withContext(Dispatchers.IO) {
        cardCatalogDao.getAllCardsOnce()
    }

    suspend fun getSetsForScanner(): List<SetEntity> = withContext(Dispatchers.IO) {
        setDao.getAllSetsOnce()
    }

    suspend fun deleteModule(context: Context, moduleId: String) {
        val module = preferences.getSnapshot().installedModules
            .firstOrNull { it.moduleId.equals(moduleId, ignoreCase = true) }
            ?: return
        zipImporter.deleteModuleData(
            context = context,
            moduleId = module.moduleId,
            moduleSetIds = module.setIds
        )
        preferences.removeInstalledModule(module.moduleId)
        _emptySpotlightCard.value = null
        ensureEmptySpotlightCardPicked()
    }

    suspend fun ensureEmptySpotlightCardPicked(forceEvenIfOwned: Boolean = false) {
        withContext(Dispatchers.IO) {
            if (_emptySpotlightCard.value != null) return@withContext
            if (!forceEvenIfOwned && collectionDao.getOwnedCardIds().isNotEmpty()) return@withContext
            if (!spotlightPickInFlight.compareAndSet(false, true)) return@withContext
            try {
                if (_emptySpotlightCard.value != null || (!forceEvenIfOwned && collectionDao.getOwnedCardIds().isNotEmpty())) {
                    return@withContext
                }
                val prefs = preferences.getSnapshot()
                if (!prefs.databaseImported && prefs.installedModules.isEmpty()) {
                    _emptySpotlightCard.value = null
                    return@withContext
                }
                val enabledLangs = prefs.orderedEnabledLanguages()

                val isHighRarity: (CardCatalogEntity) -> Boolean = { card ->
                    com.example.domain.model.isSpecialRarityBucket(card.normalizedRarityBucket())
                }
                var pool: List<CardCatalogEntity> = emptyList()
                for (lang in enabledLangs) {
                    val sets = lang.apiLanguages.flatMap { apiLang ->
                        setDao.getSetsByApiLanguageOnce(apiLang)
                    }.filter { PhysicalSetFilter.isPhysicalSet(it) && !it.language.lowercase().startsWith("zh") }
                        .shuffled()
                    for (pickedSet in sets) {
                        val highRarityCards = cardCatalogDao.getCardsBySetIdOnce(pickedSet.setId)
                            .filter { !it.language.lowercase().startsWith("zh") && isHighRarity(it) && !it.imageUrl.isNullOrBlank() }
                        if (highRarityCards.isNotEmpty()) {
                            pool = highRarityCards
                            break
                        }
                    }
                    if (pool.isNotEmpty()) break
                }
                if (pool.isEmpty()) {
                    val allSets = setDao.getAllSetsOnce()
                        .filter { PhysicalSetFilter.isPhysicalSet(it) && !it.language.lowercase().startsWith("zh") }
                        .shuffled()
                    for (anySet in allSets) {
                        val highRarityCards = cardCatalogDao.getCardsBySetIdOnce(anySet.setId)
                            .filter { !it.language.lowercase().startsWith("zh") && isHighRarity(it) }
                        if (highRarityCards.isNotEmpty()) {
                            pool = highRarityCards
                            break
                        }
                    }
                }

                if (pool.isNotEmpty()) {
                    val withImages = pool.filter { !it.imageUrl.isNullOrBlank() }
                    _emptySpotlightCard.value = (if (withImages.isNotEmpty()) withImages else pool).random()
                }
            } finally {
                spotlightPickInFlight.set(false)
            }
        }
    }

    fun observeSets(): Flow<List<SetEntity>> = setDao.observeAllSets().map { sets ->
        sets.filter { PhysicalSetFilter.isPhysicalSet(it) && !it.language.lowercase().startsWith("zh") }
    }

    fun observeSetOwnedCounts(hideUnmapped: Boolean = false): Flow<List<SetOwnedCountTuple>> =
        collectionDao.observeSetOwnedCounts(hideUnmapped)

    fun observeSetCatalogCounts(hideUnmapped: Boolean = false): Flow<List<SetCatalogCountTuple>> =
        cardCatalogDao.observeSetCatalogCounts(hideUnmapped)

    fun observeCardsInSet(setId: String): Flow<List<CardCatalogEntity>> = cardCatalogDao.observeCardsBySetId(setId)

    suspend fun getSiblingPrintVariants(card: CardCatalogEntity): List<CardCatalogEntity> =
        withContext(Dispatchers.IO) {
            val targetKey = card.cardNumberGroupKey()
            val siblings = cardCatalogDao.getCardsBySetIdOnce(card.setId)
                .filter { it.cardNumberGroupKey() == targetKey }
                .sortedPrintVariants()
            if (siblings.isNotEmpty()) siblings else listOf(card)
        }

    fun observeSealedInSet(setId: String): Flow<List<SealedProductEntity>> = sealedProductDao.observeSealedBySetId(setId)

    fun searchLocalCatalog(
        query: String,
        setId: String? = null,
        language: CardLanguage? = CardLanguage.ENGLISH
    ): Flow<List<CardCatalogEntity>> {
        val parts = buildCardSearchQueryParts(query)
        val languages = language?.apiLanguages ?: CardLanguage.entries.flatMap { it.apiLanguages }
        return cardCatalogDao.searchCards(
            query = parts.query,
            setId = setId,
            languages = languages,
            altQuery = parts.altQuery,
            localOnly = parts.localOnly,
            altLocalOnly = parts.altLocalOnly
        ).map { cards ->
            cards.filterNot { it.language.lowercase().startsWith("zh") }
        }
    }

    fun searchLocalSealed(
        query: String,
        setId: String? = null,
        language: CardLanguage? = CardLanguage.ENGLISH
    ): Flow<List<SealedProductEntity>> {
        val languages = language?.apiLanguages ?: CardLanguage.entries.flatMap { it.apiLanguages }
        return sealedProductDao.searchSealedProducts(
            query = query.trim(),
            setId = setId,
            languages = languages
        ).map { items ->
            items.filterNot { it.language.lowercase().startsWith("zh") }
        }
    }

    fun observeGroupedCollection(): Flow<List<GroupedCollectionCard>> {
        return collectionDao.observeCollectionWithCards().map { items ->
            buildGroupedCards(
                items.filterNot {
                    !it.card.cardId.startsWith("custom_") && it.card.language.lowercase().startsWith("zh")
                }
            )
        }
    }

    fun observeGroupedSealedCollection(): Flow<List<GroupedCollectionSealed>> {
        val dao = sealedCollectionDao ?: return flowOf(emptyList())
        return dao.observeSealedCollectionWithProducts().map { items ->
            buildGroupedSealed(
                items.filterNot {
                    !it.sealed.sealedId.startsWith("custom_sealed_") && it.sealed.language.lowercase().startsWith("zh")
                }
            )
        }
    }

    fun observePortfolioSummary(): Flow<PortfolioSummary> {
        val sealedFlow = sealedCollectionDao?.observeSealedCollectionWithProducts() ?: flowOf(emptyList())
        return combine(
            collectionDao.observeCollectionWithCards(),
            sealedFlow,
            preferences.prefsFlow.map {
                listOf(it.eurPlnRate, it.usdPlnRate, it.priceMetricMode, it.priceSourceMode)
            }.distinctUntilChanged()
        ) { cardItems, sealedItems, rateMeta ->
            val eurPlnRate = rateMeta[0] as Double
            val usdPlnRate = rateMeta[1] as Double
            val priceMetricMode = rateMeta[2] as String
            val priceSourceMode = rateMeta[3] as String
            val priceType = runCatching { CardmarketPriceType.valueOf(priceMetricMode) }
                .getOrDefault(CardmarketPriceType.AVG)
            val priceSource = MarketPriceSource.fromRaw(priceSourceMode)
            buildPortfolioSummary(
                items = cardItems.filterNot {
                    !it.card.cardId.startsWith("custom_") && it.card.language.lowercase().startsWith("zh")
                },
                sealedItems = sealedItems.filterNot {
                    !it.sealed.sealedId.startsWith("custom_sealed_") && it.sealed.language.lowercase().startsWith("zh")
                },
                eurPlnRate = eurPlnRate,
                priceType = priceType,
                usdPlnRate = usdPlnRate,
                priceSource = priceSource
            )
        }
    }

    fun observeChartPoints(): Flow<List<ChartPoint>> {
        return combine(
            snapshotDao.observeAllSnapshots(),
            preferences.prefsFlow.map { Triple(it.priceSourceMode, it.demoModeEnabled, it.eurPlnRate) }.distinctUntilChanged()
        ) { list, (priceSourceMode, demoMode, eurRate) ->
            val activeSource = MarketPriceSource.fromRaw(priceSourceMode).name
            val sourceSnaps = list.filter { it.priceSource.equals(activeSource, ignoreCase = true) }
                .ifEmpty { list.filter { it.priceSource.equals("CARDMARKET", ignoreCase = true) } }
            val realPoints = sourceSnaps.map { snap ->
                ChartPoint(
                    dateKey = snap.dateKey,
                    displayDate = snap.dateKey,
                    totalCardsCount = snap.totalCardsCount,
                    totalValuePln = snap.totalValuePln,
                    totalValueEur = snap.totalValueEur,
                    totalCostPln = snap.totalCostPln
                )
            }
            if (demoMode) {
                val last = realPoints.lastOrNull()
                DemoDataGenerator.portfolioChartPoints(
                    baseValuePln = last?.totalValuePln ?: 0.0,
                    baseCostPln = last?.totalCostPln ?: 0.0,
                    baseCount = last?.totalCardsCount ?: 0,
                    eurPlnRate = eurRate,
                    priceType = CardmarketPriceType.AVG
                )
            } else {
                realPoints
            }
        }
    }

    suspend fun setDailyPriceSnapshotsEnabled(enabled: Boolean) {
        preferences.setDailyPriceSnapshotsEnabled(enabled)
        if (enabled) {
            repoScope.launch { runDailySnapshotIfDue() }
        }
    }

    fun observeItemPriceHistory(
        itemType: String,
        itemId: String,
        priceSource: String = "CARDMARKET"
    ): Flow<List<ItemPriceSnapshotEntity>> {
        return itemPriceSnapshotDao?.observePriceHistoryForSource(itemType, itemId, priceSource)
            ?: flowOf(emptyList())
    }

    fun observeDemoModeEnabled(): Flow<Boolean> =
        preferences.prefsFlow.map { it.demoModeEnabled }.distinctUntilChanged()

    fun observeCardTrendRange(): Flow<com.example.domain.model.ChartRange> =
        preferences.prefsFlow.map {
            runCatching { com.example.domain.model.ChartRange.valueOf(it.cardTrendRange) }
                .getOrDefault(com.example.domain.model.ChartRange.D7)
        }.distinctUntilChanged()

    private val repositoryScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    private data class TrendFlowParams(
        val modeName: String,
        val demoMode: Boolean,
        val eurRate: Double,
        val usdRate: Double,
        val priceSourceMode: String,
        val trendRangeName: String,
        val displayCurrency: String
    )

    private val sharedItemPriceTrendsFlow: Flow<Map<String, ItemPriceTrend>> by lazy {
        val dao = itemPriceSnapshotDao ?: return@lazy flowOf(emptyMap())
        combine(
            dao.observeSnapshotSignature(),
            preferences.prefsFlow.map {
                TrendFlowParams(
                    modeName = it.priceMetricMode,
                    demoMode = it.demoModeEnabled,
                    eurRate = it.eurPlnRate,
                    usdRate = it.usdPlnRate,
                    priceSourceMode = it.priceSourceMode,
                    trendRangeName = it.cardTrendRange,
                    displayCurrency = it.displayCurrency
                )
            }.distinctUntilChanged()
        ) { signature, params ->
            signature to params
        }.map { (signature, params) ->
            val modeName = params.modeName
            val demoMode = params.demoMode
            val eurRate = params.eurRate
            val usdRate = params.usdRate
            val globalPriceSource = MarketPriceSource.fromRaw(params.priceSourceMode)
            val trendRangeName = params.trendRangeName
            withContext(Dispatchers.IO) {
                val priceType = runCatching { CardmarketPriceType.valueOf(modeName) }
                    .getOrDefault(CardmarketPriceType.AVG)
                val trendRange = runCatching { com.example.domain.model.ChartRange.valueOf(trendRangeName) }
                    .getOrDefault(com.example.domain.model.ChartRange.D7)
                if (demoMode) {
                    val result = HashMap<String, ItemPriceTrend>()
                    for (card in cardCatalogDao.getAllPricedCardsOnce()) {
                        val manualPln = card.manualPricePln?.takeIf { it > 0.0 }
                        if (manualPln != null) {
                            DemoDataGenerator.trendForItem(
                                "card", card.cardId, manualPln, priceType, trendRange, isManual = true
                            )?.let {
                                result[ItemPriceTrend.key("card", card.cardId)] = it
                                result[ItemPriceTrend.holoCardKey(card.cardId)] = it
                            }
                            continue
                        }
                        val normalEff = card.effectiveUnitPricePln(
                            variant = CardVariant.NORMAL,
                            eurPlnRate = eurRate,
                            priceType = priceType,
                            usdPlnRate = usdRate,
                            priceSource = globalPriceSource
                        )?.takeIf { it > 0.0 }
                        val holoEff = card.effectiveUnitPricePln(
                            variant = CardVariant.HOLO,
                            eurPlnRate = eurRate,
                            priceType = priceType,
                            usdPlnRate = usdRate,
                            priceSource = globalPriceSource
                        )?.takeIf { it > 0.0 }
                        val normalTrend = when {
                            normalEff != null -> DemoDataGenerator.trendForItem("card", card.cardId, normalEff, priceType, trendRange, isHolo = false)
                            holoEff != null -> DemoDataGenerator.trendForItem("card", card.cardId, holoEff, priceType, trendRange, isHolo = true)
                            else -> null
                        }
                        val holoTrend = when {
                            holoEff != null -> DemoDataGenerator.trendForItem("card", card.cardId, holoEff, priceType, trendRange, isHolo = true)
                            normalEff != null -> DemoDataGenerator.trendForItem("card", card.cardId, normalEff, priceType, trendRange, isHolo = false)
                            else -> null
                        }
                        normalTrend?.let { result[ItemPriceTrend.key("card", card.cardId)] = it }
                        holoTrend?.let { result[ItemPriceTrend.holoCardKey(card.cardId)] = it }
                    }
                    for (sealed in sealedProductDao.getAllPricedSealedOnce()) {
                        val manualPln = sealed.manualPricePln?.takeIf { it > 0.0 }
                        if (manualPln != null) {
                            DemoDataGenerator.trendForItem(
                                "sealed", sealed.sealedId, manualPln, priceType, trendRange, isManual = true
                            )?.let { result[ItemPriceTrend.key("sealed", sealed.sealedId)] = it }
                            continue
                        }
                        val eff = sealed.effectiveUnitPricePln(
                            eurPlnRate = eurRate,
                            priceType = priceType,
                            usdPlnRate = usdRate,
                            priceSource = globalPriceSource
                        )?.takeIf { it > 0.0 }
                        DemoDataGenerator.trendForItem("sealed", sealed.sealedId, eff, priceType, trendRange)?.let {
                            result[ItemPriceTrend.key("sealed", sealed.sealedId)] = it
                        }
                    }
                    return@withContext result
                }
                val count = signature.substringBefore(':').toIntOrNull() ?: 0
                if (count < 2) return@withContext emptyMap()
                val cutoffKey = when (trendRange) {
                    com.example.domain.model.ChartRange.D7 -> LocalDate.now().minusDays(7L).toString()
                    com.example.domain.model.ChartRange.D30 -> LocalDate.now().minusDays(30L).toString()
                    com.example.domain.model.ChartRange.D90 -> LocalDate.now().minusDays(90L).toString()
                    com.example.domain.model.ChartRange.ALL -> "0000-00-00"
                }
                val rows = dao.getBoundarySnapshotsSinceDateOnce(cutoffKey)
                if (rows.isEmpty()) return@withContext emptyMap()
                val liveCardsById = cardCatalogDao.getAllPricedCardsOnce().associateBy { it.cardId }
                val liveSealedById = sealedProductDao.getAllPricedSealedOnce().associateBy { it.sealedId }
                val latestByKey = HashMap<String, ItemPriceSnapshotEntity>(rows.size / 2 + 1)
                val prevByKey = HashMap<String, ItemPriceSnapshotEntity>(rows.size / 2 + 1)
                for (row in rows) {
                    val expectedSource = when (row.itemType) {
                        "card" -> liveCardsById[row.itemId]?.resolveEffectivePriceSource(
                            globalPriceSource, CardVariant.NORMAL, priceType
                        )?.name ?: globalPriceSource.name
                        "sealed" -> liveSealedById[row.itemId]?.resolveEffectivePriceSource(
                            globalPriceSource, priceType
                        )?.name ?: globalPriceSource.name
                        else -> globalPriceSource.name
                    }
                    if (!row.priceSource.equals(expectedSource, ignoreCase = true)) continue
                    val key = ItemPriceTrend.key(row.itemType, row.itemId)
                    if (!latestByKey.containsKey(key)) {
                        latestByKey[key] = row
                    } else if (!prevByKey.containsKey(key)) {
                        prevByKey[key] = row
                    }
                }
                val result = HashMap<String, ItemPriceTrend>(prevByKey.size)
                for ((key, prev) in prevByKey) {
                    val latest = latestByKey[key] ?: continue
                    val isTcgSource = latest.priceSource.equals("TCGPLAYER", ignoreCase = true)
                    val liveCard = if (latest.itemType == "card") liveCardsById[latest.itemId] else null
                    val liveSealed = if (latest.itemType == "sealed") liveSealedById[latest.itemId] else null
                    val hasManualOverride = when (latest.itemType) {
                        "card" -> liveCard != null && liveCard.preferredPriceSource.isNullOrBlank() && (liveCard.manualPricePln ?: 0.0) > 0.0
                        "sealed" -> liveSealed != null && liveSealed.preferredPriceSource.isNullOrBlank() && (liveSealed.manualPricePln ?: 0.0) > 0.0
                        else -> false
                    }
                    val useManual = hasManualOverride && (latest.manualPricePln ?: 0.0) > 0.0 && (prev.manualPricePln ?: 0.0) > 0.0
                    val hasDedicatedLiveNormal = if (latest.itemType == "card") {
                        if (isTcgSource) (liveCard?.tcgMarketUsd ?: 0.0) > 0.0 else (liveCard?.avg7Eur ?: 0.0) > 0.0
                    } else {
                        true
                    }
                    val hasDedicatedLiveHolo = if (latest.itemType == "card") {
                        if (isTcgSource) (liveCard?.tcgMarketHoloUsd ?: 0.0) > 0.0 else (liveCard?.avgHoloEur ?: 0.0) > 0.0
                    } else {
                        false
                    }
                    val liveNormalPln: Double? = when {
                        useManual -> liveCard?.manualPricePln ?: liveSealed?.manualPricePln
                        latest.itemType == "card" -> if (isTcgSource) {
                            liveCard?.effectiveTcgplayerPriceUsd(CardVariant.NORMAL, priceType)?.times(usdRate)
                        } else {
                            liveCard?.effectiveMarketPriceEur(CardVariant.NORMAL, priceType)?.times(eurRate)
                        }
                        latest.itemType == "sealed" -> if (isTcgSource) {
                            liveSealed?.effectiveTcgplayerPriceUsd(priceType)?.times(usdRate)
                        } else {
                            liveSealed?.effectiveMarketPriceEur(priceType)?.times(eurRate)
                        }
                        else -> null
                    }?.takeIf { it > 0.0 }
                    val curVal = liveNormalPln ?: if (useManual) {
                        latest.manualPricePln
                    } else if (latest.itemType == "card" && !hasDedicatedLiveNormal && hasDedicatedLiveHolo) {
                        latest.avgHoloPricePln?.takeIf { it > 0.0 }
                    } else {
                        resolveSnapshotPriceForMetric(latest, priceType, isHolo = false)
                    }
                    val prevVal = if (useManual) {
                        prev.manualPricePln
                    } else if (latest.itemType == "card") {
                        if (hasDedicatedLiveNormal) {
                            prev.avgPricePln?.takeIf { it > 0.0 }
                        } else if (hasDedicatedLiveHolo) {
                            prev.avgHoloPricePln?.takeIf { it > 0.0 }
                        } else {
                            resolveSnapshotPriceForMetric(prev, priceType, isHolo = false)
                        }
                    } else {
                        resolveSnapshotPriceForMetric(prev, priceType, isHolo = false)
                    }
                    val sameNormalPrice = curVal != null && prevVal != null && if (params.displayCurrency == "EUR" && eurRate > 0.0) {
                        com.example.ui.util.Formatters.formatEur(curVal / eurRate) == com.example.ui.util.Formatters.formatEur(prevVal / eurRate)
                    } else {
                        String.format(java.util.Locale.US, "%.2f", curVal) == String.format(java.util.Locale.US, "%.2f", prevVal)
                    }
                    if (curVal != null && prevVal != null && prevVal > 0.0 && !sameNormalPrice) {
                        val delta = curVal - prevVal
                        val pct = (delta / prevVal) * 100.0
                        result[key] = ItemPriceTrend(deltaPln = delta, deltaPercent = pct)
                    }
                    if (latest.itemType == "card") {
                        val liveHoloPln = when {
                            useManual -> liveCard?.manualPricePln
                            hasDedicatedLiveHolo -> if (isTcgSource) {
                                liveCard?.tcgMarketHoloUsd?.takeIf { it > 0.0 }?.times(usdRate)
                            } else {
                                liveCard?.avgHoloEur?.takeIf { it > 0.0 }?.times(eurRate)
                            }
                            else -> if (isTcgSource) {
                                liveCard?.tcgMarketUsd?.takeIf { it > 0.0 }?.times(usdRate)
                            } else {
                                liveCard?.avg7Eur?.takeIf { it > 0.0 }?.times(eurRate)
                            }
                        }?.takeIf { it > 0.0 }
                        val curHolo = liveHoloPln ?: if (useManual) {
                            latest.manualPricePln
                        } else if (hasDedicatedLiveHolo) {
                            latest.avgHoloPricePln?.takeIf { it > 0.0 }
                        } else {
                            latest.avgPricePln?.takeIf { it > 0.0 }
                        }
                        val prevHolo = if (useManual) {
                            prev.manualPricePln
                        } else if (hasDedicatedLiveHolo) {
                            prev.avgHoloPricePln?.takeIf { it > 0.0 }
                        } else {
                            prev.avgPricePln?.takeIf { it > 0.0 }
                        }
                        val sameHoloPrice = curHolo != null && prevHolo != null && if (params.displayCurrency == "EUR" && eurRate > 0.0) {
                            com.example.ui.util.Formatters.formatEur(curHolo / eurRate) == com.example.ui.util.Formatters.formatEur(prevHolo / eurRate)
                        } else {
                            String.format(java.util.Locale.US, "%.2f", curHolo) == String.format(java.util.Locale.US, "%.2f", prevHolo)
                        }
                        if (curHolo != null && prevHolo != null && prevHolo > 0.0 && !sameHoloPrice) {
                            val delta = curHolo - prevHolo
                            val pct = (delta / prevHolo) * 100.0
                            result[ItemPriceTrend.holoCardKey(latest.itemId)] = ItemPriceTrend(deltaPln = delta, deltaPercent = pct)
                        }
                    }
                }
                result
            }
        }.shareIn(repositoryScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)
    }

    fun observeItemPriceTrends(): Flow<Map<String, ItemPriceTrend>> = sharedItemPriceTrendsFlow

    private fun resolveSnapshotPriceForMetric(
        snap: ItemPriceSnapshotEntity,
        priceType: CardmarketPriceType,
        isHolo: Boolean = false
    ): Double? {
        val market = if (isHolo) {
            when (priceType) {
                CardmarketPriceType.LOW -> snap.lowHoloPricePln ?: snap.lowPricePln ?: snap.avgHoloPricePln ?: snap.avgPricePln
                CardmarketPriceType.AVG -> snap.avgHoloPricePln ?: snap.avgPricePln ?: snap.lowHoloPricePln ?: snap.lowPricePln
            }
        } else {
            when (priceType) {
                CardmarketPriceType.LOW -> snap.lowPricePln ?: snap.avgPricePln ?: snap.lowHoloPricePln ?: snap.avgHoloPricePln
                CardmarketPriceType.AVG -> snap.avgPricePln ?: snap.lowPricePln ?: snap.avgHoloPricePln ?: snap.lowHoloPricePln
            }
        }
        return (market ?: snap.manualPricePln ?: snap.pricePln).takeIf { it > 0.0 }
    }

    suspend fun recordItemPriceSnapshot(
        itemType: String,
        itemId: String,
        pricePln: Double?,
        eurPlnRate: Double? = null,
        avgPricePln: Double? = null,
        lowPricePln: Double? = null,
        avgHoloPricePln: Double? = null,
        lowHoloPricePln: Double? = null,
        manualPricePln: Double? = null,
        priceSource: String = "CARDMARKET"
    ) = withContext(Dispatchers.IO) {
        val dao = itemPriceSnapshotDao ?: return@withContext
        val cleanAvg = avgPricePln?.takeIf { it > 0.0 }
        val cleanLow = lowPricePln?.takeIf { it > 0.0 }
        val cleanAvgHolo = avgHoloPricePln?.takeIf { it > 0.0 }
        val cleanLowHolo = lowHoloPricePln?.takeIf { it > 0.0 }
        val cleanManual = manualPricePln?.takeIf { it > 0.0 }
        val effectivePrice = pricePln?.takeIf { it > 0.0 }
            ?: cleanManual ?: cleanAvg ?: cleanLow ?: cleanAvgHolo ?: cleanLowHolo ?: return@withContext
        if (itemId.isBlank()) return@withContext
        val rate = eurPlnRate ?: preferences.getSnapshot().eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        dao.upsert(
            ItemPriceSnapshotEntity(
                itemType = itemType,
                itemId = itemId,
                dateKey = todayKey,
                pricePln = effectivePrice,
                eurPlnRate = rate,
                recordedAt = System.currentTimeMillis(),
                avgPricePln = cleanAvg,
                lowPricePln = cleanLow,
                avgHoloPricePln = cleanAvgHolo,
                lowHoloPricePln = cleanLowHolo,
                manualPricePln = cleanManual,
                priceSource = priceSource.ifBlank { "CARDMARKET" }
            )
        )
    }

    suspend fun setManualCardPricePln(cardId: String, manualPricePln: Double?) {
        withContext(Dispatchers.IO) {
            val sanitized = manualPricePln?.takeIf { it > 0.0 }
            cardCatalogDao.updateManualPricePln(cardId, sanitized)
            val card = cardCatalogDao.getCardById(cardId)
            if (card != null) {
                val rate = preferences.getSnapshot().eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30
                val avgPln = card.effectiveMarketPriceEur(CardVariant.NORMAL, CardmarketPriceType.AVG)?.times(rate)
                val lowPln = card.effectiveMarketPriceEur(CardVariant.NORMAL, CardmarketPriceType.LOW)?.times(rate)
                val effective = sanitized ?: avgPln ?: lowPln
                if (effective != null && effective > 0.0) {
                    recordItemPriceSnapshot(
                        itemType = "card",
                        itemId = cardId,
                        pricePln = effective,
                        eurPlnRate = rate,
                        avgPricePln = avgPln,
                        lowPricePln = lowPln,
                        manualPricePln = sanitized
                    )
                }
            } else if (sanitized != null) {
                recordItemPriceSnapshot(
                    itemType = "card",
                    itemId = cardId,
                    pricePln = sanitized,
                    manualPricePln = sanitized
                )
            }
            recordTodaySnapshot()
        }
    }

    suspend fun setManualSealedPricePln(sealedId: String, manualPricePln: Double?) {
        withContext(Dispatchers.IO) {
            val sanitized = manualPricePln?.takeIf { it > 0.0 }
            sealedProductDao.updateManualPricePln(sealedId, sanitized)
            val sealed = sealedProductDao.getSealedByIdsOnce(listOf(sealedId)).firstOrNull()
            if (sealed != null) {
                val rate = preferences.getSnapshot().eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30
                val avgPln = sealed.effectiveMarketPriceEur(CardmarketPriceType.AVG)?.times(rate)
                val lowPln = sealed.effectiveMarketPriceEur(CardmarketPriceType.LOW)?.times(rate)
                val effective = sanitized ?: avgPln ?: lowPln
                if (effective != null && effective > 0.0) {
                    recordItemPriceSnapshot(
                        itemType = "sealed",
                        itemId = sealedId,
                        pricePln = effective,
                        eurPlnRate = rate,
                        avgPricePln = avgPln,
                        lowPricePln = lowPln,
                        manualPricePln = sanitized
                    )
                }
            } else if (sanitized != null) {
                recordItemPriceSnapshot(
                    itemType = "sealed",
                    itemId = sealedId,
                    pricePln = sanitized,
                    manualPricePln = sanitized
                )
            }
            recordTodaySnapshot()
        }
    }

    suspend fun refreshPriceForCard(
        card: CardCatalogEntity,
        force: Boolean = false
    ): CardCatalogEntity = withContext(Dispatchers.IO) {
        val client = priceClient ?: return@withContext card
        val productId = card.cardmarketProductId ?: return@withContext card
        val now = System.currentTimeMillis()
        val staleWindowMs = 12L * 60L * 60L * 1000L
        if (!force && card.priceUpdatedAt > 0L && (now - card.priceUpdatedAt) < staleWindowMs) {
            return@withContext card
        }

        val result = client.fetchPriceGuide(
            targetProductIds = setOf(productId),
            lastKnownTag = null,
            forceDownload = true
        ) ?: return@withContext card

        val resolved = result.pricesByProductId[productId]
        if (resolved != null && resolved.hasAnyPrice) {
            cardCatalogDao.updateCardPricingByProductId(
                productId = productId,
                trendEur = resolved.trendEur,
                trendHoloEur = resolved.trendHoloEur,
                avg7Eur = resolved.avg7Eur,
                avgHoloEur = resolved.avgHoloEur,
                lowEur = resolved.lowEur,
                lowHoloEur = resolved.lowHoloEur,
                cardmarketUpdated = result.createdAt,
                priceUpdatedAt = now
            )
            if (card.cardId in collectionDao.getOwnedCardIds()) {
                recordTodaySnapshot()
            }
            cardCatalogDao.getCardById(card.cardId) ?: card.copy(
                trendEur = resolved.trendEur,
                trendHoloEur = resolved.trendHoloEur,
                avg7Eur = resolved.avg7Eur,
                avgHoloEur = resolved.avgHoloEur,
                lowEur = resolved.lowEur,
                lowHoloEur = resolved.lowHoloEur,
                cardmarketUpdated = result.createdAt,
                priceUpdatedAt = now
            )
        } else {
            cardCatalogDao.updateCardPricing(
                cardId = card.cardId,
                trendEur = card.trendEur,
                trendHoloEur = card.trendHoloEur,
                avg7Eur = card.avg7Eur,
                avgHoloEur = card.avgHoloEur,
                lowEur = card.lowEur,
                lowHoloEur = card.lowHoloEur,
                cardmarketUpdated = card.cardmarketUpdated,
                priceUpdatedAt = now
            )
            card.copy(priceUpdatedAt = now)
        }
    }

    suspend fun refreshPriceForSealed(
        sealed: SealedProductEntity,
        force: Boolean = false
    ): SealedProductEntity = withContext(Dispatchers.IO) {
        val client = priceClient ?: return@withContext sealed
        val productId = sealed.cardmarketProductId ?: return@withContext sealed
        val now = System.currentTimeMillis()
        val staleWindowMs = 12L * 60L * 60L * 1000L
        if (!force && sealed.priceUpdatedAt > 0L && (now - sealed.priceUpdatedAt) < staleWindowMs) {
            return@withContext sealed
        }

        val result = client.fetchPriceGuide(
            targetProductIds = setOf(productId),
            lastKnownTag = null,
            forceDownload = true
        ) ?: return@withContext sealed

        val resolved = result.pricesByProductId[productId]
        if (resolved != null && resolved.hasAnyPrice) {
            sealedProductDao.updateSealedPricingByProductId(
                productId = productId,
                trendEur = resolved.trendEur,
                avg7Eur = resolved.avg7Eur,
                lowEur = resolved.lowEur,
                priceUpdatedAt = now
            )
            if (sealedCollectionDao?.getOwnedSealedIds()?.contains(sealed.sealedId) == true) {
                recordTodaySnapshot()
            }
            sealed.copy(
                trendEur = resolved.trendEur,
                avg7Eur = resolved.avg7Eur,
                lowEur = resolved.lowEur,
                priceUpdatedAt = now
            )
        } else {
            sealedProductDao.updateSealedPricingByProductId(
                productId = productId,
                trendEur = sealed.trendEur,
                avg7Eur = sealed.avg7Eur,
                lowEur = sealed.lowEur,
                priceUpdatedAt = now
            )
            sealed.copy(priceUpdatedAt = now)
        }
    }

    suspend fun syncCollectionPricesAndRecordSnapshot(
        forceAll: Boolean = false,
        context: Context? = null
    ): Result<PriceSyncStats> = withContext(Dispatchers.IO) {
        runCatching {
            val client = priceClient
                ?: throw IllegalStateException("Klient Cardmarket nie jest dostępny.")
            healOwnedCardsMetadataFromCatalog()
            val prefs = preferences.getSnapshot()
            val liveRate = client.fetchEurPlnRate() ?: prefs.eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30
            val liveUsdRate = tcgplayerPriceClient.fetchUsdPlnRate()
                ?: prefs.usdPlnRate.takeIf { it in 2.0..8.0 }
                ?: 4.10
            val globalSource = MarketPriceSource.fromRaw(prefs.priceSourceMode)

            val cardProductIds = cardCatalogDao.getAllCardmarketProductIdsOnce().toSet()
            val sealedProductIds = sealedProductDao.getAllSealedProductIdsOnce().toSet()
            val allProductIds = cardProductIds + sealedProductIds

            val now = System.currentTimeMillis()
            val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

            if (allProductIds.isEmpty()) {
                // Still sync TCGplayer prices immediately for any items without Cardmarket IDs
                syncTcgplayerCatalogPricesInternal(globalSource = globalSource, nowMs = now)
                preferences.updatePriceSyncMeta(
                    eurPlnRate = liveRate,
                    syncedAtMillis = now,
                    snapshotDateKey = todayKey,
                    usdPlnRate = liveUsdRate
                )
                recordTodaySnapshot(overrideRate = liveRate, overrideUsdRate = liveUsdRate)
            repoScope.launch { syncHistoricalCardmarketPricesForCollection() }
                return@runCatching PriceSyncStats(
                    checkedCount = 0,
                    pricedCount = 0,
                    eurPlnRate = liveRate
                )
            }

            // 1. Update Cardmarket S3 prices FIRST so sets reflect updated prices immediately
            val guideResult = client.fetchPriceGuide(
                targetProductIds = allProductIds,
                lastKnownTag = prefs.lastPriceGuideTag,
                forceDownload = forceAll
            ) ?: throw IllegalStateException("Nie udało się pobrać pliku cen Cardmarket.")

            var pricedCount = 0
            if (!guideResult.notModified) {
                val applyUpdates: suspend () -> Unit = {
                    for ((productId, entry) in guideResult.pricesByProductId) {
                        if (!entry.hasAnyPrice) continue
                        var matchedAny = false
                        if (productId in cardProductIds) {
                            cardCatalogDao.updateCardPricingByProductId(
                                productId = productId,
                                trendEur = entry.trendEur,
                                trendHoloEur = entry.trendHoloEur,
                                avg7Eur = entry.avg7Eur,
                                avgHoloEur = entry.avgHoloEur,
                                lowEur = entry.lowEur,
                                lowHoloEur = entry.lowHoloEur,
                                cardmarketUpdated = guideResult.createdAt,
                                priceUpdatedAt = now
                            )
                            matchedAny = true
                        }
                        if (productId in sealedProductIds) {
                            sealedProductDao.updateSealedPricingByProductId(
                                productId = productId,
                                trendEur = entry.trendEur,
                                avg7Eur = entry.avg7Eur,
                                lowEur = entry.lowEur,
                                priceUpdatedAt = now
                            )
                            matchedAny = true
                        }
                        if (matchedAny) pricedCount++
                    }
                    // Clear Collectr fallback manualPricePln whenever Cardmarket provides a live price
                    val customCardsWithCm = collectionDao.getCollectionWithCardsOnce()
                        .map { it.card }
                        .distinctBy { it.cardId }
                        .filter {
                            it.cardId.startsWith("custom_collectr_") &&
                                (it.manualPricePln ?: 0.0) > 0.0 &&
                                ((it.avg7Eur ?: 0.0) > 0.0 || (it.avgHoloEur ?: 0.0) > 0.0 || (it.trendEur ?: 0.0) > 0.0)
                        }
                        .map { it.copy(manualPricePln = null) }
                    if (customCardsWithCm.isNotEmpty()) {
                        cardCatalogDao.upsertCards(customCardsWithCm)
                    }
                    val customSealedWithCm = sealedCollectionDao?.getSealedCollectionWithProductsOnce().orEmpty()
                        .map { it.sealed }
                        .distinctBy { it.sealedId }
                        .filter {
                            it.sealedId.startsWith("custom_sealed_collectr_") &&
                                (it.manualPricePln ?: 0.0) > 0.0 &&
                                ((it.avg7Eur ?: 0.0) > 0.0 || (it.trendEur ?: 0.0) > 0.0)
                        }
                        .map { it.copy(manualPricePln = null) }
                    if (customSealedWithCm.isNotEmpty()) {
                        sealedProductDao.upsertSealedProducts(customSealedWithCm)
                    }
                }
                if (database != null) {
                    database.withTransaction { applyUpdates() }
                } else {
                    applyUpdates()
                }
            }

            // 2. Immediately sync TCGplayer prices (owned + unmapped CM fallback + full catalog if TCGplayer is active)
            syncTcgplayerCatalogPricesInternal(globalSource = globalSource, nowMs = now)

            preferences.updatePriceSyncMeta(
                eurPlnRate = liveRate,
                syncedAtMillis = now,
                snapshotDateKey = todayKey,
                priceGuideTag = guideResult.remoteVersionTag,
                priceGuideUpdatedAtMillis = guideResult.remoteUpdatedAtMillis,
                usdPlnRate = liveUsdRate
            )
            recordTodaySnapshot(overrideRate = liveRate, overrideUsdRate = liveUsdRate)
            repoScope.launch { syncHistoricalCardmarketPricesForCollection() }

            if (!guideResult.notModified && context != null) {
                val sortedSnaps = snapshotDao.getSnapshotsForSourceOnce(globalSource.name)
                    .sortedByDescending { it.dateKey }
                val latestSnap = sortedSnaps.firstOrNull()
                if (latestSnap != null) {
                    val useLow = prefs.priceMetricMode.equals("LOW", ignoreCase = true)
                    val curVal = if (useLow) (latestSnap.totalValueLowPln ?: latestSnap.totalValuePln) else latestSnap.totalValuePln
                    val prevSnap = sortedSnaps.firstOrNull { it.dateKey < latestSnap.dateKey }
                    val prevVal = prevSnap?.let {
                        if (useLow) (it.totalValueLowPln ?: it.totalValuePln) else it.totalValuePln
                    }
                    val deltaPln = if (prevVal != null) curVal - prevVal else null
                    val deltaPct = if (prevVal != null && prevVal > 0.0) ((curVal - prevVal) / prevVal) * 100.0 else null
                    com.example.data.remote.VaultNotifications.postPriceUpdateSilent(
                        context = context.applicationContext,
                        totalValuePln = curVal,
                        deltaPln = deltaPln,
                        deltaPct = deltaPct
                    )
                }
            }

            PriceSyncStats(
                checkedCount = allProductIds.size,
                pricedCount = pricedCount,
                eurPlnRate = liveRate
            )
        }
    }

    suspend fun checkAndSyncCardmarketPricesIfDue(context: Context? = null) {
        val result = runCatching {
            val prefs = preferences.getSnapshot()
            if (!prefs.databaseImported) return
            healOwnedCardsMetadataFromCatalog()

            val zone = java.time.ZoneId.systemDefault()
            val nowZdt = java.time.ZonedDateTime.now(zone)
            val now = System.currentTimeMillis()

            // Determine current twice-daily window (morning: 06:00-17:59, evening: 18:00-05:59)
            val isEveningWindow = nowZdt.hour >= 18 || nowZdt.hour < 6
            val windowDate = if (nowZdt.hour < 6) nowZdt.toLocalDate().minusDays(1) else nowZdt.toLocalDate()
            val windowStart = windowDate
                .atTime(if (isEveningWindow) 18 else 6, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()

            // If we already synced inside the current morning/evening window, skip.
            if (prefs.lastPriceSyncAtMillis >= windowStart) {
                return
            }
            syncCollectionPricesAndRecordSnapshot(forceAll = false, context = context).getOrThrow()
        }
        val err = result.exceptionOrNull()
        if (err != null && context != null) {
            com.example.data.remote.VaultNotifications.postError(
                context = context.applicationContext,
                title = "Błąd aktualizacji cen",
                message = err.localizedMessage ?: err.javaClass.simpleName,
                notificationId = com.example.data.remote.VaultNotifications.NOTIF_ID_SYNC_ERROR
            )
        }
    }

    suspend fun healOwnedCardsMetadataFromCatalog() {
        withContext(Dispatchers.IO) {
            val ownedWithoutProductId = collectionDao.getCollectionWithCardsOnce()
                .map { it.card }
                .distinctBy { it.cardId }
                .filter { it.cardmarketProductId == null }

            val sealedWithoutProductId = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
                .orEmpty()
                .map { it.sealed }
                .distinctBy { it.sealedId }
                .filter { it.cardmarketProductId == null }

            if (ownedWithoutProductId.isEmpty() && sealedWithoutProductId.isEmpty()) return@withContext

            val cardMatches = ArrayList<Pair<String, CardCatalogEntity>>()
            if (ownedWithoutProductId.isNotEmpty()) {
                val catalogCards = cardCatalogDao.getAllCardsWithProductIdOnce()
                if (catalogCards.isNotEmpty()) {
                    val byApiAndName = catalogCards.groupBy {
                        "${it.language.lowercase()}|${it.effectiveApiCardId().lowercase()}|${it.name.trim().lowercase()}"
                    }
                    val bySetNameAndNumber = catalogCards.groupBy {
                        "${it.language.lowercase()}|${it.setName.trim().lowercase()}|${it.localId.trim().trimStart('0').lowercase()}|${it.name.trim().lowercase()}"
                    }
                    val bySetNameAndDisplay = catalogCards.groupBy {
                        "${it.language.lowercase()}|${it.setName.trim().lowercase()}|${it.displayNumber.trim().lowercase()}"
                    }

                    for (oldCard in ownedWithoutProductId) {
                        val lang = oldCard.language.lowercase()
                        val nameKey = oldCard.name.trim().lowercase()
                        val apiKey = "$lang|${oldCard.effectiveApiCardId().lowercase()}|$nameKey"
                        val setNumKey = "$lang|${oldCard.setName.trim().lowercase()}|${oldCard.localId.trim().trimStart('0').lowercase()}|$nameKey"
                        val setDispKey = "$lang|${oldCard.setName.trim().lowercase()}|${oldCard.displayNumber.trim().lowercase()}"

                        val match = byApiAndName[apiKey]?.firstOrNull()
                            ?: bySetNameAndNumber[setNumKey]?.firstOrNull()
                            ?: bySetNameAndDisplay[setDispKey]?.firstOrNull()
                        if (match != null && match.cardmarketProductId != null) {
                            cardMatches.add(oldCard.cardId to match)
                        }
                    }
                }
            }

            val sealedMatches = ArrayList<Pair<String, SealedProductEntity>>()
            if (sealedWithoutProductId.isNotEmpty()) {
                val catalogSealed = sealedProductDao.getAllSealedWithProductIdOnce()
                if (catalogSealed.isNotEmpty()) {
                    val bySetAndName = catalogSealed.groupBy {
                        "${it.language.lowercase()}|${it.setCode.trim().lowercase()}|${it.name.trim().lowercase()}"
                    }
                    val byName = catalogSealed.groupBy {
                        "${it.language.lowercase()}|${it.name.trim().lowercase()}"
                    }
                    for (oldSealed in sealedWithoutProductId) {
                        val lang = oldSealed.language.lowercase()
                        val nameKey = oldSealed.name.trim().lowercase()
                        val match = bySetAndName["$lang|${oldSealed.setCode.trim().lowercase()}|$nameKey"]?.firstOrNull()
                            ?: byName["$lang|$nameKey"]?.firstOrNull()
                        if (match != null && match.cardmarketProductId != null) {
                            sealedMatches.add(oldSealed.sealedId to match)
                        }
                    }
                }
            }

            if (cardMatches.isEmpty() && sealedMatches.isEmpty()) return@withContext

            val applyHeal: suspend () -> Unit = {
                for ((oldCardId, match) in cardMatches) {
                    val pid = match.cardmarketProductId ?: continue
                    cardCatalogDao.updateCardProductIdAndPricing(
                        cardId = oldCardId,
                        productId = pid,
                        trendEur = match.trendEur,
                        trendHoloEur = match.trendHoloEur,
                        avg7Eur = match.avg7Eur,
                        avgHoloEur = match.avgHoloEur,
                        lowEur = match.lowEur,
                        lowHoloEur = match.lowHoloEur,
                        cardmarketUpdated = match.cardmarketUpdated,
                        priceUpdatedAt = match.priceUpdatedAt
                    )
                }
                for ((oldSealedId, match) in sealedMatches) {
                    val pid = match.cardmarketProductId ?: continue
                    sealedProductDao.updateSealedProductIdAndPricing(
                        sealedId = oldSealedId,
                        productId = pid,
                        trendEur = match.trendEur,
                        avg7Eur = match.avg7Eur,
                        lowEur = match.lowEur,
                        priceUpdatedAt = match.priceUpdatedAt
                    )
                }
            }
            if (database != null) {
                database.withTransaction { applyHeal() }
            } else {
                applyHeal()
            }
        }
    }

    private suspend fun runDailySnapshotIfDue() {
        checkAndSyncCardmarketPricesIfDue()
    }

    suspend fun setHiddenSetIds(setIds: Set<String>) {
        preferences.setHiddenSetIds(setIds)
    }

    suspend fun setCustomRarityOrder(order: List<String>) {
        preferences.setCustomRarityOrder(order)
    }

    suspend fun setDefaultCollectionSort(sortName: String) {
        preferences.setDefaultCollectionSort(sortName)
    }

    suspend fun setDefaultCollectionSealedSort(sortName: String) {
        preferences.setDefaultCollectionSealedSort(sortName)
    }

    suspend fun setDefaultSetCardsSort(sortName: String) {
        preferences.setDefaultSetCardsSort(sortName)
    }

    suspend fun setDefaultSetSealedSort(sortName: String) {
        preferences.setDefaultSetSealedSort(sortName)
    }

    suspend fun setHideUnmappedSealed(hide: Boolean) {
        preferences.setHideUnmappedSealed(hide)
    }

    suspend fun addCustomSet(name: String, language: String = "en") {
        preferences.addCustomSet(name, language)
    }

    suspend fun removeCustomSet(name: String) {
        preferences.removeCustomSet(name)
    }

    suspend fun setPriceMetricMode(modeName: String) {
        preferences.setPriceMetricMode(modeName)
        withContext(Dispatchers.IO) {
            recordTodaySnapshot()
        }
    }

    suspend fun setPriceSourceMode(source: MarketPriceSource) {
        preferences.setPriceSourceMode(source.name)
        withContext(Dispatchers.IO) {
            if (source == MarketPriceSource.TCGPLAYER) {
                val liveUsd = tcgplayerPriceClient.fetchUsdPlnRate()
                if (liveUsd != null) {
                    val snap = preferences.getSnapshot()
                    preferences.updatePriceSyncMeta(
                        eurPlnRate = snap.eurPlnRate,
                        syncedAtMillis = snap.lastPriceSyncAtMillis,
                        usdPlnRate = liveUsd
                    )
                }
                syncTcgplayerCatalogPricesInternal(globalSource = MarketPriceSource.TCGPLAYER)
            }
            recordTodaySnapshot()
        }
    }

    suspend fun setCardPreferredPriceSource(cardId: String, source: MarketPriceSource?) {
        withContext(Dispatchers.IO) {
            cardCatalogDao.updatePreferredPriceSource(cardId, source?.name)
            if (source == MarketPriceSource.TCGPLAYER) {
                ensureCardTcgplayerPriceLoaded(cardId)
                // Re-verify the user didn't switch back to Cardmarket while network call was in flight
                val current = cardCatalogDao.getCardById(cardId)?.preferredPriceSource
                if (!current.equals(MarketPriceSource.TCGPLAYER.name, ignoreCase = true)) {
                    return@withContext
                }
            }
            recordTodaySnapshot()
        }
    }

    suspend fun setSealedPreferredPriceSource(sealedId: String, source: MarketPriceSource?) {
        withContext(Dispatchers.IO) {
            sealedProductDao.updatePreferredPriceSource(sealedId, source?.name)
            if (source == MarketPriceSource.TCGPLAYER) {
                ensureSealedTcgplayerPriceLoaded(sealedId)
                val current = sealedProductDao.getSealedByIdsOnce(listOf(sealedId)).firstOrNull()?.preferredPriceSource
                if (!current.equals(MarketPriceSource.TCGPLAYER.name, ignoreCase = true)) {
                    return@withContext
                }
            }
            recordTodaySnapshot()
        }
    }

    suspend fun syncHistoricalCardmarketPricesForCollection() = withContext(Dispatchers.IO) {
        val itemDao = itemPriceSnapshotDao ?: return@withContext
        if (!cmHistorySyncMutex.tryLock()) return@withContext
        try {
            val ownedCards = collectionDao.getCollectionWithCardsOnce()
            val ownedSealed = sealedCollectionDao?.getSealedCollectionWithProductsOnce().orEmpty()

            val allCatalogCards = cardCatalogDao.getAllCardsWithProductIdOnce()
            val allCatalogSealed = sealedProductDao.getAllSealedWithProductIdOnce()

            val cardsByCmId = (allCatalogCards + ownedCards.map { it.card }).distinctBy { it.cardId }
                .filter { (it.cardmarketProductId ?: 0L) > 0L }
                .groupBy { it.cardmarketProductId!! }
            val sealedByCmId = (allCatalogSealed + ownedSealed.map { it.sealed }).distinctBy { it.sealedId }
                .filter { (it.cardmarketProductId ?: 0L) > 0L }
                .groupBy { it.cardmarketProductId!! }

            val targetProductIds = HashSet<Long>().apply {
                addAll(cardsByCmId.keys)
                addAll(sealedByCmId.keys)
            }
            if (targetProductIds.isEmpty()) return@withContext

            val index = cardmarketHistoryClient.fetchIndex() ?: return@withContext
            if (index.dates.isEmpty()) return@withContext

            // Determine which dates are already cached using lightweight SQL COUNT(*) GROUP BY dateKey
            val dateCounts = itemDao.getDateCountsForSourceOnce("CARDMARKET")
            val existingCardCountByDate = HashMap<String, Int>()
            val existingSealedCountByDate = HashMap<String, Int>()
            for (row in dateCounts) {
                if (row.itemType == "card") {
                    existingCardCountByDate[row.dateKey] = row.cnt
                } else if (row.itemType == "sealed") {
                    existingSealedCountByDate[row.dateKey] = row.cnt
                }
            }

            val ownedCardIds = ownedCards.map { it.card }.distinctBy { it.cardId }
                .filter { (it.cardmarketProductId ?: 0L) > 0L }.map { it.cardId }
            val ownedSealedIds = ownedSealed.map { it.sealed }.distinctBy { it.sealedId }
                .filter { (it.cardmarketProductId ?: 0L) > 0L }.map { it.sealedId }
            val existingOwnedCardDates = if (ownedCardIds.isNotEmpty()) {
                ownedCardIds.chunked(400).flatMap { chunk ->
                    itemDao.getExistingDatesForItemsOnce("card", chunk, "CARDMARKET")
                }.toHashSet()
            } else {
                emptySet()
            }
            val existingOwnedSealedDates = if (ownedSealedIds.isNotEmpty()) {
                ownedSealedIds.chunked(400).flatMap { chunk ->
                    itemDao.getExistingDatesForItemsOnce("sealed", chunk, "CARDMARKET")
                }.toHashSet()
            } else {
                emptySet()
            }

            val totalCatalogCards = cardsByCmId.values.sumOf { it.size }
            val totalCatalogSealed = sealedByCmId.values.sumOf { it.size }
            val existingPortfolioDates = snapshotDao.getSnapshotsForSourceOnce("CARDMARKET")
                .map { it.dateKey }
                .toHashSet()
            val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val hasOwnedCmItems = ownedCardIds.isNotEmpty() || ownedSealedIds.isNotEmpty()

            val itemsMissingDates = HashSet<String>()
            val portfolioOnlyMissingDates = ArrayList<String>()
            for (dateKey in index.dates) {
                val ownedCardDateMissing = ownedCardIds.isNotEmpty() && dateKey !in existingOwnedCardDates
                val ownedSealedDateMissing = ownedSealedIds.isNotEmpty() && dateKey !in existingOwnedSealedDates
                val catalogCardsIncomplete = totalCatalogCards > 0 &&
                    (existingCardCountByDate[dateKey] ?: 0) < (totalCatalogCards * 0.5).toInt().coerceAtLeast(1)
                val catalogSealedIncomplete = totalCatalogSealed > 0 &&
                    (existingSealedCountByDate[dateKey] ?: 0) < (totalCatalogSealed * 0.5).toInt().coerceAtLeast(1)
                val portfolioDateMissing = hasOwnedCmItems && dateKey != todayKey && dateKey !in existingPortfolioDates
                if (ownedCardDateMissing || ownedSealedDateMissing || catalogCardsIncomplete || catalogSealedIncomplete) {
                    itemsMissingDates.add(dateKey)
                } else if (portfolioDateMissing) {
                    portfolioOnlyMissingDates.add(dateKey)
                }
            }
            if (itemsMissingDates.isEmpty() && portfolioOnlyMissingDates.isEmpty()) return@withContext

            val prefs = preferences.getSnapshot()
            val fallbackEurPlnRate = prefs.eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30
            val nowMs = System.currentTimeMillis()
            if (portfolioOnlyMissingDates.isNotEmpty()) {
                refreshBackfilledPortfolioSnapshots(
                    ownedCards = ownedCards,
                    ownedSealed = ownedSealed,
                    todayKey = todayKey,
                    eurPlnRateFallback = fallbackEurPlnRate,
                    usdPlnRate = prefs.usdPlnRate,
                    nowMs = nowMs
                )
                existingPortfolioDates.addAll(
                    snapshotDao.getSnapshotsForSourceOnce("CARDMARKET").map { it.dateKey }
                )
            }
            val missingDates = index.dates.filter { it in itemsMissingDates }
            if (missingDates.isEmpty()) return@withContext
            val earliestMissing = runCatching { LocalDate.parse(missingDates.first()).minusDays(7).toString() }
                .getOrDefault(missingDates.first())
            val latestMissing = missingDates.last()
            val historicalEurRates: Map<String, Double> = runCatching {
                priceClient?.fetchHistoricalEurPlnRates(earliestMissing, latestMissing).orEmpty()
            }.getOrDefault(emptyMap())
            val totalCostPln = ownedCards.sumOf { it.item.purchasePricePln * it.item.quantity.coerceAtLeast(1) } +
                ownedSealed.sumOf { it.item.purchasePricePln * it.item.quantity.coerceAtLeast(1) }
            val totalCount = ownedCards.sumOf { it.item.quantity.coerceAtLeast(1) } +
                ownedSealed.sumOf { it.item.quantity.coerceAtLeast(1) }

            for (dateKey in missingDates) {
                val dayResult = cardmarketHistoryClient.fetchDayPrices(dateKey, targetProductIds) ?: continue
                if (dayResult.pricesByProductId.isEmpty()) continue

                val eurPlnRate = com.example.data.remote.CardmarketPriceGuideClient.resolveRateForDate(
                    dateKey = dateKey,
                    ratesByDate = historicalEurRates,
                    fallbackRate = fallbackEurPlnRate
                )

                val existingCardIdsForDay = itemDao.getExistingItemIdsForDateOnce("card", dateKey, "CARDMARKET").toHashSet()
                val existingSealedIdsForDay = itemDao.getExistingItemIdsForDateOnce("sealed", dateKey, "CARDMARKET").toHashSet()

                val itemSnapsToUpsert = ArrayList<ItemPriceSnapshotEntity>()
                for ((cmId, entry) in dayResult.pricesByProductId) {
                    val avgPln = entry.avgEur?.takeIf { it > 0.0 }?.times(eurPlnRate)
                    val avgHoloPln = entry.avgHoloEur?.takeIf { it > 0.0 }?.times(eurPlnRate)
                    val effPln = avgPln ?: avgHoloPln ?: continue

                    cardsByCmId[cmId]?.forEach { card ->
                        if (card.cardId !in existingCardIdsForDay) {
                            itemSnapsToUpsert.add(
                                ItemPriceSnapshotEntity(
                                    itemType = "card",
                                    itemId = card.cardId,
                                    dateKey = dateKey,
                                    pricePln = effPln,
                                    eurPlnRate = eurPlnRate,
                                    recordedAt = nowMs,
                                    avgPricePln = avgPln,
                                    lowPricePln = null,
                                    avgHoloPricePln = avgHoloPln,
                                    lowHoloPricePln = null,
                                    manualPricePln = card.manualPricePln?.takeIf { it > 0.0 },
                                    priceSource = "CARDMARKET"
                                )
                            )
                            existingCardIdsForDay.add(card.cardId)
                        }
                    }

                    sealedByCmId[cmId]?.forEach { sealed ->
                        if (sealed.sealedId !in existingSealedIdsForDay) {
                            itemSnapsToUpsert.add(
                                ItemPriceSnapshotEntity(
                                    itemType = "sealed",
                                    itemId = sealed.sealedId,
                                    dateKey = dateKey,
                                    pricePln = effPln,
                                    eurPlnRate = eurPlnRate,
                                    recordedAt = nowMs,
                                    avgPricePln = avgPln,
                                    lowPricePln = null,
                                    avgHoloPricePln = null,
                                    lowHoloPricePln = null,
                                    manualPricePln = sealed.manualPricePln?.takeIf { it > 0.0 },
                                    priceSource = "CARDMARKET"
                                )
                            )
                            existingSealedIdsForDay.add(sealed.sealedId)
                        }
                    }
                }

                if (itemSnapsToUpsert.isNotEmpty()) {
                    val writeBatch: suspend () -> Unit = {
                        itemSnapsToUpsert.chunked(500).forEach { chunk ->
                            itemDao.upsertAll(chunk)
                        }
                    }
                    if (database != null) {
                        database.withTransaction { writeBatch() }
                    } else {
                        writeBatch()
                    }
                }

                // Backfill portfolio snapshot for past dates that don't have one yet (never overwrite existing)
                if (dateKey != todayKey && dateKey !in existingPortfolioDates) {
                    var dayTotalPln = 0.0
                    for (row in ownedCards) {
                        val qty = row.item.quantity.coerceAtLeast(1)
                        val variant = runCatching { CardVariant.valueOf(row.item.variant) }.getOrDefault(CardVariant.NORMAL)
                        val isHolo = variant == CardVariant.HOLO || variant == CardVariant.REVERSE_HOLO || variant == CardVariant.FIRST_EDITION
                        val hasExplicitSource = !row.card.preferredPriceSource.isNullOrBlank()
                        val manualPln = if (!hasExplicitSource) row.card.manualPricePln?.takeIf { it > 0.0 } else null
                        val cmEntry = row.card.cardmarketProductId?.let { dayResult.pricesByProductId[it] }
                        val useDedicatedHolo = isHolo && (row.card.avgHoloEur ?: 0.0) > 0.0
                        val unitPln = manualPln
                            ?: (if (useDedicatedHolo) (cmEntry?.avgHoloEur ?: cmEntry?.avgEur) else (cmEntry?.avgEur ?: cmEntry?.avgHoloEur))?.times(eurPlnRate)
                            ?: row.card.effectiveUnitPricePln(variant, eurPlnRate, CardmarketPriceType.AVG, prefs.usdPlnRate, MarketPriceSource.CARDMARKET)
                            ?: 0.0
                        dayTotalPln += unitPln * qty
                    }
                    for (row in ownedSealed) {
                        val qty = row.item.quantity.coerceAtLeast(1)
                        val hasExplicitSource = !row.sealed.preferredPriceSource.isNullOrBlank()
                        val manualPln = if (!hasExplicitSource) row.sealed.manualPricePln?.takeIf { it > 0.0 } else null
                        val cmEntry = row.sealed.cardmarketProductId?.let { dayResult.pricesByProductId[it] }
                        val unitPln = manualPln
                            ?: cmEntry?.avgEur?.times(eurPlnRate)
                            ?: row.sealed.effectiveUnitPricePln(eurPlnRate, CardmarketPriceType.AVG, prefs.usdPlnRate, MarketPriceSource.CARDMARKET)
                            ?: 0.0
                        dayTotalPln += unitPln * qty
                    }
                    if (dayTotalPln > 0.0) {
                        snapshotDao.upsertSnapshot(
                            PortfolioSnapshotEntity(
                                dateKey = dateKey,
                                totalValuePln = dayTotalPln,
                                totalValueEur = dayTotalPln / eurPlnRate,
                                totalCostPln = totalCostPln,
                                eurPlnRate = eurPlnRate,
                                totalCardsCount = totalCount,
                                recordedAt = nowMs,
                                priceSource = "CARDMARKET"
                            )
                        )
                        existingPortfolioDates.add(dateKey)
                    }
                }
            }
        } catch (_: Throwable) {
            // Silent background backfill
        } finally {
            cmHistorySyncMutex.unlock()
        }
    }

    suspend fun syncTcgplayerPricesForSet(setId: String) {
        withContext(Dispatchers.IO) {
            runCatching {
                val set = setDao.getAllSetsOnce().firstOrNull { it.setId == setId } ?: return@runCatching
                val cards = cardCatalogDao.getCardsBySetIdOnce(setId)
                val sealed = sealedProductDao.getAllSealedOnce().filter { it.setId == setId }
                val cardIds = cards.mapNotNull { it.tcgplayerProductId?.takeIf { id -> id > 0L } }.toHashSet()
                val sealedIds = sealed.mapNotNull { it.tcgplayerProductId?.takeIf { id -> id > 0L } }.toHashSet()
                val targetIds = HashSet<Long>().apply {
                    addAll(cardIds)
                    addAll(sealedIds)
                }
                if (targetIds.isEmpty()) return@runCatching

                val nowMs = System.currentTimeMillis()
                val quotes = tcgplayerPriceClient.fetchPrices(
                    targetIds = targetIds,
                    installedSets = listOf(set),
                    useBulkSetFeeds = true,
                    directFallbackIds = emptySet()
                )
                if (quotes.isEmpty()) return@runCatching

                val applyUpdates: suspend () -> Unit = {
                    for ((tcgId, q) in quotes) {
                        if (!q.hasAnyPrice) continue
                        if (tcgId in cardIds) {
                            cardCatalogDao.updateCardTcgPricingByTcgplayerId(
                                tcgplayerId = tcgId,
                                marketUsd = q.marketUsd,
                                lowUsd = q.lowUsd,
                                marketHoloUsd = q.marketHoloUsd,
                                lowHoloUsd = q.lowHoloUsd,
                                priceUpdatedAt = nowMs
                            )
                        }
                        if (tcgId in sealedIds) {
                            sealedProductDao.updateSealedTcgPricingByTcgplayerId(
                                tcgplayerId = tcgId,
                                marketUsd = q.marketUsd ?: q.marketHoloUsd,
                                lowUsd = q.lowUsd ?: q.lowHoloUsd,
                                priceUpdatedAt = nowMs
                            )
                        }
                    }
                }
                if (database != null) {
                    database.withTransaction { applyUpdates() }
                } else {
                    applyUpdates()
                }
            }
        }
    }

    suspend fun exportCollectrDiagnosticsTxtToUri(context: Context, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val report = com.example.data.remote.CollectrImportManager.formatLastDiagnosticReportTxt()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(report.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("Nie udało się otworzyć strumienia zapisu.")
                Unit
            }
        }

    suspend fun ensureCardTcgplayerPriceLoaded(cardId: String) {
        withContext(Dispatchers.IO) {
            val card = cardCatalogDao.getCardById(cardId) ?: return@withContext
            val tcgId = card.tcgplayerProductId?.takeIf { it > 0L } ?: return@withContext
            val hasAnyTcg = listOf(card.tcgMarketUsd, card.tcgLowUsd, card.tcgMarketHoloUsd, card.tcgLowHoloUsd)
                .any { it != null && it > 0.0 }
            if (hasAnyTcg) return@withContext
            val quote = tcgplayerPriceClient.fetchSingleProductPrice(tcgId) ?: return@withContext
            cardCatalogDao.updateCardTcgPricingByTcgplayerId(
                tcgplayerId = tcgId,
                marketUsd = quote.marketUsd,
                lowUsd = quote.lowUsd,
                marketHoloUsd = quote.marketHoloUsd,
                lowHoloUsd = quote.lowHoloUsd,
                priceUpdatedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun ensureSealedTcgplayerPriceLoaded(sealedId: String) {
        withContext(Dispatchers.IO) {
            val sealed = sealedProductDao.getSealedByIdsOnce(listOf(sealedId)).firstOrNull() ?: return@withContext
            val tcgId = sealed.tcgplayerProductId?.takeIf { it > 0L } ?: return@withContext
            val hasAnyTcg = listOf(sealed.tcgMarketUsd, sealed.tcgLowUsd).any { it != null && it > 0.0 }
            if (hasAnyTcg) return@withContext
            val quote = tcgplayerPriceClient.fetchSingleProductPrice(tcgId) ?: return@withContext
            sealedProductDao.updateSealedTcgPricingByTcgplayerId(
                tcgplayerId = tcgId,
                marketUsd = quote.marketUsd,
                lowUsd = quote.lowUsd,
                priceUpdatedAt = System.currentTimeMillis()
            )
        }
    }

    private suspend fun syncTcgplayerCatalogPricesInternal(
        globalSource: MarketPriceSource,
        nowMs: Long = System.currentTimeMillis()
    ) {
        runCatching {
            val ownedCards = collectionDao.getCollectionWithCardsOnce()
                .mapNotNull { it.card.tcgplayerProductId?.takeIf { id -> id > 0L } }
            val ownedSealed = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
                ?.mapNotNull { it.sealed.tcgplayerProductId?.takeIf { id -> id > 0L } }
                .orEmpty()
            val unmappedCmCards = cardCatalogDao.getUnmappedCmCardTcgplayerIdsOnce()
            val unmappedCmSealed = sealedProductDao.getUnmappedCmSealedTcgplayerIdsOnce()

            val targetIds = HashSet<Long>()
            targetIds.addAll(ownedCards)
            targetIds.addAll(ownedSealed)
            targetIds.addAll(unmappedCmCards)
            targetIds.addAll(unmappedCmSealed)
            if (globalSource == MarketPriceSource.TCGPLAYER) {
                targetIds.addAll(cardCatalogDao.getAllTcgplayerProductIdsOnce())
                targetIds.addAll(sealedProductDao.getAllSealedTcgplayerProductIdsOnce())
            }
            if (targetIds.isEmpty()) return

            val ownedTargetIds = HashSet<Long>().apply {
                addAll(ownedCards)
                addAll(ownedSealed)
            }
            val sets = setDao.getAllSetsOnce()
            val quotes = tcgplayerPriceClient.fetchPrices(
                targetIds = targetIds,
                installedSets = sets,
                useBulkSetFeeds = globalSource == MarketPriceSource.TCGPLAYER || targetIds.size > 10,
                directFallbackIds = ownedTargetIds
            )
            if (quotes.isEmpty()) return

            val cardTcgIds = cardCatalogDao.getAllTcgplayerProductIdsOnce().toHashSet()
            val sealedTcgIds = sealedProductDao.getAllSealedTcgplayerProductIdsOnce().toHashSet()

            val applyTcgUpdates: suspend () -> Unit = {
                for ((tcgId, q) in quotes) {
                    if (!q.hasAnyPrice) continue
                    if (tcgId in cardTcgIds) {
                        cardCatalogDao.updateCardTcgPricingByTcgplayerId(
                            tcgplayerId = tcgId,
                            marketUsd = q.marketUsd,
                            lowUsd = q.lowUsd,
                            marketHoloUsd = q.marketHoloUsd,
                            lowHoloUsd = q.lowHoloUsd,
                            priceUpdatedAt = nowMs
                        )
                    }
                    if (tcgId in sealedTcgIds) {
                        sealedProductDao.updateSealedTcgPricingByTcgplayerId(
                            tcgplayerId = tcgId,
                            marketUsd = q.marketUsd ?: q.marketHoloUsd,
                            lowUsd = q.lowUsd ?: q.lowHoloUsd,
                            priceUpdatedAt = nowMs
                        )
                    }
                }
            }
            if (database != null) {
                database.withTransaction { applyTcgUpdates() }
            } else {
                applyTcgUpdates()
            }
        }
    }

    fun observeDistinctRarities(): Flow<List<String>> = cardCatalogDao.observeDistinctRarities()

    suspend fun setEnabledLanguages(languages: Set<CardLanguage>) {
        preferences.setEnabledLanguages(languages)
        withContext(Dispatchers.IO) {
            val enabled = preferences.getSnapshot().orderedEnabledLanguages()
            val currentSpotlight = _emptySpotlightCard.value
            if (currentSpotlight != null &&
                currentSpotlight.cardLanguage() !in enabled &&
                collectionDao.getOwnedCardIds().isEmpty()
            ) {
                _emptySpotlightCard.value = null
                ensureEmptySpotlightCardPicked()
            }
        }
    }

    suspend fun addCardToCollection(
        card: CardCatalogEntity,
        variant: CardVariant,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double = 0.0
    ): Long {
        return withContext(Dispatchers.IO) {
            cardCatalogDao.upsertCard(card)
            val entity = CollectionItemEntity(
                cardId = card.cardId,
                variant = variant.name,
                condition = condition.name,
                quantity = quantity.coerceAtLeast(1),
                purchasePricePln = purchasePricePln.coerceAtLeast(0.0),
                addedAt = System.currentTimeMillis()
            )
            val id = collectionDao.insertItem(entity)
            _emptySpotlightCard.value = null
            recordTodaySnapshot()
            repoScope.launch { syncHistoricalCardmarketPricesForCollection() }
            id
        }
    }

    suspend fun updateCollectionEntry(
        entryId: Long,
        variant: CardVariant,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double? = null
    ) {
        withContext(Dispatchers.IO) {
            val existing = collectionDao.getItemById(entryId) ?: return@withContext
            collectionDao.updateItem(
                existing.copy(
                    variant = variant.name,
                    condition = condition.name,
                    quantity = quantity.coerceAtLeast(1),
                    purchasePricePln = (purchasePricePln ?: existing.purchasePricePln).coerceAtLeast(0.0)
                )
            )
            recordTodaySnapshot()
        }
    }

    suspend fun deleteCollectionEntry(entryId: Long) {
        withContext(Dispatchers.IO) {
            collectionDao.deleteItemById(entryId)
            recordTodaySnapshot()
            if (collectionDao.getOwnedCardIds().isEmpty()) {
                _emptySpotlightCard.value = null
                ensureEmptySpotlightCardPicked()
            }
        }
    }

    suspend fun addSealedToCollection(
        sealed: SealedProductEntity,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double = 0.0
    ): Long {
        val dao = sealedCollectionDao ?: return -1L
        return withContext(Dispatchers.IO) {
            sealedProductDao.upsertSealedProduct(sealed)
            val entity = SealedCollectionItemEntity(
                sealedId = sealed.sealedId,
                condition = condition.name,
                quantity = quantity.coerceAtLeast(1),
                purchasePricePln = purchasePricePln.coerceAtLeast(0.0),
                addedAt = System.currentTimeMillis()
            )
            val id = dao.insertItem(entity)
            recordTodaySnapshot()
            repoScope.launch { syncHistoricalCardmarketPricesForCollection() }
            id
        }
    }

    suspend fun updateSealedCollectionEntry(
        entryId: Long,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double? = null
    ) {
        val dao = sealedCollectionDao ?: return
        withContext(Dispatchers.IO) {
            val existing = dao.getItemById(entryId) ?: return@withContext
            dao.updateItem(
                existing.copy(
                    condition = condition.name,
                    quantity = quantity.coerceAtLeast(1),
                    purchasePricePln = (purchasePricePln ?: existing.purchasePricePln).coerceAtLeast(0.0)
                )
            )
            recordTodaySnapshot()
        }
    }

    suspend fun deleteSealedCollectionEntry(entryId: Long) {
        val dao = sealedCollectionDao ?: return
        withContext(Dispatchers.IO) {
            dao.deleteItemById(entryId)
            recordTodaySnapshot()
        }
    }

    suspend fun addCustomCardToCollection(
        context: Context,
        name: String,
        setName: String,
        number: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        purchasePricePln: Double?,
        language: String = "en",
        variant: CardVariant = CardVariant.NORMAL,
        rarity: String = "Custom"
    ): Result<CardCatalogEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Podaj nazwę karty." }
            val cleanSetName = setName.trim().ifEmpty { "Custom" }
            val cleanNumber = number.trim()
            val cleanLang = when (language.trim().lowercase()) {
                "jp", "ja", "japanese" -> "ja"
                "zh", "cn", "chinese" -> "zh"
                else -> "en"
            }
            val cleanRarity = rarity.trim().ifEmpty { "Custom" }

            val cardId = "custom_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}"
            val savedImagePath = imageUri?.let { uri ->
                saveCustomCardImage(context, cardId, uri)
            }

            val numberParts = DatabaseZipImporter.parseCardNumber(cleanNumber, 0)
            val entity = CardCatalogEntity(
                cardId = cardId,
                setId = "CUSTOM",
                setName = cleanSetName,
                localId = numberParts.localId,
                setCardCount = numberParts.setCardCount,
                displayNumber = numberParts.displayNumber,
                name = cleanName,
                rarity = cleanRarity,
                category = "Pokemon",
                imageUrl = savedImagePath,
                hasNormal = true,
                hasHolo = true,
                hasReverse = true,
                hasFirstEdition = false,
                manualPricePln = manualPricePln?.takeIf { it > 0.0 },
                language = cleanLang,
                apiCardId = cardId,
                cardmarketProductId = cardmarketId?.takeIf { it > 0L }
            )

            cardCatalogDao.upsertCards(listOf(entity))
            collectionDao.insertItem(
                CollectionItemEntity(
                    cardId = entity.cardId,
                    variant = variant.name,
                    condition = CardCondition.NM.name,
                    quantity = 1,
                    purchasePricePln = (purchasePricePln ?: 0.0).coerceAtLeast(0.0),
                    addedAt = System.currentTimeMillis()
                )
            )

            val finalEntity = if (entity.cardmarketProductId != null) {
                runCatching { refreshPriceForCard(entity, force = true) }.getOrDefault(entity)
            } else {
                entity
            }
            recordTodaySnapshot()
            finalEntity
        }
    }

    suspend fun addCustomProductToCollection(
        context: Context,
        name: String,
        setName: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        purchasePricePln: Double?,
        language: String = "en"
    ): Result<SealedProductEntity> = withContext(Dispatchers.IO) {
        val dao = sealedCollectionDao ?: return@withContext Result.failure(
            IllegalStateException("Brak dostępu do bazy produktów.")
        )
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Podaj nazwę produktu." }
            val cleanSetName = setName.trim().ifEmpty { "Custom" }
            val cleanLang = when (language.trim().lowercase()) {
                "jp", "ja", "japanese" -> "ja"
                "zh", "cn", "chinese" -> "zh"
                else -> "en"
            }

            val sealedId = "custom_sealed_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}"
            val savedImagePath = imageUri?.let { uri ->
                saveCustomCardImage(context, sealedId, uri)
            }

            val entity = SealedProductEntity(
                sealedId = sealedId,
                setId = "CUSTOM",
                setName = cleanSetName,
                setCode = "CUSTOM",
                name = cleanName,
                imageUrl = savedImagePath,
                language = cleanLang,
                cardmarketProductId = cardmarketId?.takeIf { it > 0L },
                manualPricePln = manualPricePln?.takeIf { it > 0.0 }
            )

            sealedProductDao.upsertSealedProduct(entity)
            dao.insertItem(
                SealedCollectionItemEntity(
                    sealedId = entity.sealedId,
                    quantity = 1,
                    purchasePricePln = (purchasePricePln ?: 0.0).coerceAtLeast(0.0),
                    addedAt = System.currentTimeMillis()
                )
            )

            val finalEntity = if (entity.cardmarketProductId != null) {
                runCatching { refreshPriceForSealed(entity, force = true) }.getOrDefault(entity)
            } else {
                entity
            }
            recordTodaySnapshot()
            finalEntity
        }
    }

    suspend fun updateCustomCard(
        context: Context,
        existingCard: CardCatalogEntity,
        name: String,
        setName: String,
        number: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        language: String,
        rarity: String
    ): Result<CardCatalogEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Podaj nazwę karty." }
            val cleanSetName = setName.trim().ifEmpty { "Custom" }
            val cleanNumber = number.trim()
            val cleanLang = when (language.trim().lowercase()) {
                "jp", "ja", "japanese" -> "ja"
                "zh", "cn", "chinese" -> "zh"
                else -> "en"
            }
            val cleanRarity = rarity.trim().ifEmpty { "Custom" }
            val savedImagePath = imageUri?.let { uri ->
                saveCustomCardImage(context, existingCard.cardId, uri)
            } ?: existingCard.imageUrl
            val numberParts = DatabaseZipImporter.parseCardNumber(cleanNumber, 0)

            val updated = existingCard.copy(
                name = cleanName,
                setName = cleanSetName,
                localId = numberParts.localId,
                setCardCount = numberParts.setCardCount,
                displayNumber = numberParts.displayNumber,
                rarity = cleanRarity,
                imageUrl = savedImagePath,
                language = cleanLang,
                cardmarketProductId = cardmarketId?.takeIf { it > 0L },
                manualPricePln = manualPricePln?.takeIf { it > 0.0 }
            )
            cardCatalogDao.upsertCards(listOf(updated))
            val finalEntity = if (updated.cardmarketProductId != null && updated.cardmarketProductId != existingCard.cardmarketProductId) {
                runCatching { refreshPriceForCard(updated, force = true) }.getOrDefault(updated)
            } else {
                updated
            }
            recordTodaySnapshot()
            finalEntity
        }
    }

    suspend fun updateCustomProduct(
        context: Context,
        existingSealed: SealedProductEntity,
        name: String,
        setName: String,
        imageUri: Uri?,
        cardmarketId: Long?,
        manualPricePln: Double?,
        language: String
    ): Result<SealedProductEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Podaj nazwę produktu." }
            val cleanSetName = setName.trim().ifEmpty { "Custom" }
            val cleanLang = when (language.trim().lowercase()) {
                "jp", "ja", "japanese" -> "ja"
                "zh", "cn", "chinese" -> "zh"
                else -> "en"
            }
            val savedImagePath = imageUri?.let { uri ->
                saveCustomCardImage(context, existingSealed.sealedId, uri)
            } ?: existingSealed.imageUrl

            val updated = existingSealed.copy(
                name = cleanName,
                setName = cleanSetName,
                imageUrl = savedImagePath,
                language = cleanLang,
                cardmarketProductId = cardmarketId?.takeIf { it > 0L },
                manualPricePln = manualPricePln?.takeIf { it > 0.0 }
            )
            sealedProductDao.upsertSealedProduct(updated)
            val finalEntity = if (updated.cardmarketProductId != null && updated.cardmarketProductId != existingSealed.cardmarketProductId) {
                runCatching { refreshPriceForSealed(updated, force = true) }.getOrDefault(updated)
            } else {
                updated
            }
            recordTodaySnapshot()
            finalEntity
        }
    }

    suspend fun updateCustomSet(
        oldName: String,
        newName: String,
        newLanguage: String
    ) = withContext(Dispatchers.IO) {
        val cleanOld = oldName.trim()
        val cleanNew = newName.trim()
        if (cleanOld.isEmpty() || cleanNew.isEmpty()) return@withContext
        val cleanLang = when (newLanguage.trim().lowercase()) {
            "jp", "ja", "japanese" -> "ja"
            "zh", "cn", "chinese" -> "zh"
            else -> "en"
        }
        preferences.updateCustomSet(cleanOld, cleanNew, cleanLang)
        cardCatalogDao.updateCustomCardsSetMeta(cleanOld, cleanNew, cleanLang)
        sealedProductDao.updateCustomSealedSetMeta(cleanOld, cleanNew, cleanLang)
    }

    suspend fun deleteSnapshot(dateKey: String) = withContext(Dispatchers.IO) {
        snapshotDao.deleteSnapshotByDateKey(dateKey)
    }

    private fun saveCustomCardImage(context: Context, cardId: String, uri: Uri): String? {
        return runCatching {
            val dir = java.io.File(context.filesDir, "custom_cards").apply { mkdirs() }
            val outFile = java.io.File(dir, "$cardId.jpg")
            val maxDim = 1200

            // Pass 1: read dimensions without allocating full 12-48 MP pixel buffer in RAM
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                while ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2) {
                    sampleSize *= 2
                }
            }

            // Pass 2: decode downsampled bitmap safely
            val decodeOpts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            val scaled = if (rawBitmap.width > maxDim || rawBitmap.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / rawBitmap.width, maxDim.toFloat() / rawBitmap.height)
                val w = (rawBitmap.width * ratio).toInt().coerceAtLeast(1)
                val h = (rawBitmap.height * ratio).toInt().coerceAtLeast(1)
                val s = android.graphics.Bitmap.createScaledBitmap(rawBitmap, w, h, true)
                if (s !== rawBitmap) rawBitmap.recycle()
                s
            } else {
                rawBitmap
            }

            try {
                outFile.outputStream().use { fos ->
                    scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fos)
                }
            } finally {
                scaled.recycle()
            }
            outFile.absolutePath
        }.getOrNull()
    }

    suspend fun clearPriceHistory() {
        withContext(Dispatchers.IO) {
            snapshotDao.clearSnapshots()
            itemPriceSnapshotDao?.clearAll()
            recordTodaySnapshot()
            repoScope.launch { syncHistoricalCardmarketPricesForCollection() }
        }
    }

    fun observePortfolioSnapshots(): Flow<List<PortfolioSnapshotEntity>> =
        snapshotDao.observeAllSnapshots()

    suspend fun setDeveloperModeEnabled(enabled: Boolean) {
        preferences.setDeveloperModeEnabled(enabled)
    }

    suspend fun setGyroCardTiltEnabled(enabled: Boolean) {
        preferences.setGyroCardTiltEnabled(enabled)
    }

    suspend fun setDisplayCurrency(currency: String) {
        preferences.setDisplayCurrency(currency)
    }

    suspend fun setDefaultGridColumns(columns: Int) {
        preferences.setDefaultGridColumns(columns)
    }

    suspend fun setCardTrendRange(range: com.example.domain.model.ChartRange) {
        preferences.setCardTrendRange(range.name)
    }

    fun observeAllPersistedStates(): Flow<List<com.example.data.local.PersistedStateEntry>> =
        preferences.allPersistedStatesFlow

    suspend fun updatePersistedState(
        store: com.example.data.local.PersistedStateStore,
        key: String,
        type: com.example.data.local.PersistedStateType,
        rawValue: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        preferences.updatePersistedState(store, key, type, rawValue)
    }

    suspend fun resetPersistedState(
        store: com.example.data.local.PersistedStateStore,
        key: String,
        type: com.example.data.local.PersistedStateType
    ) {
        withContext(Dispatchers.IO) {
            preferences.resetPersistedState(store, key, type)
        }
    }

    suspend fun removeObsoletePreferences() {
        withContext(Dispatchers.IO) {
            preferences.removeObsoleteKeys()
        }
    }

    suspend fun resetAllPersistedStates(keepDeveloperMode: Boolean = true) {
        withContext(Dispatchers.IO) {
            preferences.resetAllPersistedStates(keepDeveloperMode)
        }
    }

    suspend fun resetHiddenStates(context: Context) {
        withContext(Dispatchers.IO) {
            context.getSharedPreferences(com.example.data.local.VaultHintKeys.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            preferences.resetHiddenStates()
        }
    }

    suspend fun clearCollection() {
        withContext(Dispatchers.IO) {
            collectionDao.clearCollection()
            sealedCollectionDao?.clearSealedCollection()
            snapshotDao.clearSnapshots()
            itemPriceSnapshotDao?.clearAll()
            _emptySpotlightCard.value = null
            ensureEmptySpotlightCardPicked()
        }
    }

    suspend fun exportBackupToUri(context: Context, uri: Uri): Result<Int> {
        return withContext(Dispatchers.IO) {
            val prefs = preferences.getSnapshot()
            val items = collectionDao.getCollectionWithCardsOnce()
            val sealedItems = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
                .orEmpty()
            val snapshots = snapshotDao.getAllSnapshotsOnce()
            val customSetsMap = LinkedHashMap<String, BackupCustomSetDto>()
            prefs.customSets.forEach { cs ->
                val clean = cs.name.trim()
                if (clean.isNotEmpty() && !clean.equals("Custom", ignoreCase = true)) {
                    customSetsMap[clean.lowercase()] = BackupCustomSetDto(name = clean, language = cs.language)
                }
            }
            items.filter { it.card.cardId.startsWith("custom_") }.forEach { pair ->
                val clean = pair.card.setName.trim()
                if (clean.isNotEmpty() && !clean.equals("Custom", ignoreCase = true)) {
                    customSetsMap.putIfAbsent(clean.lowercase(), BackupCustomSetDto(name = clean, language = pair.card.language))
                }
            }
            sealedItems.filter { it.sealed.sealedId.startsWith("custom_sealed_") }.forEach { pair ->
                val clean = pair.sealed.setName.trim()
                if (clean.isNotEmpty() && !clean.equals("Custom", ignoreCase = true)) {
                    customSetsMap.putIfAbsent(clean.lowercase(), BackupCustomSetDto(name = clean, language = pair.sealed.language))
                }
            }

            val payload = BackupPayloadDto(
                schemaVersion = 7,
                exportedAt = System.currentTimeMillis(),
                eurPlnRate = prefs.eurPlnRate,
                usdPlnRate = prefs.usdPlnRate,
                items = items.map { pair ->
                    BackupCollectionItemDto(
                        cardId = pair.card.cardId,
                        setId = pair.card.setId,
                        setName = pair.card.setName.trim().ifEmpty { "Custom" },
                        localId = pair.card.localId,
                        setCardCount = pair.card.setCardCount,
                        displayNumber = pair.card.displayNumber,
                        name = pair.card.name,
                        rarity = pair.card.rarity,
                        category = pair.card.category,
                        imageUrl = null,
                        hasNormal = pair.card.hasNormal,
                        hasHolo = pair.card.hasHolo,
                        hasReverse = pair.card.hasReverse,
                        hasFirstEdition = pair.card.hasFirstEdition,
                        trendEur = pair.card.trendEur,
                        trendHoloEur = pair.card.trendHoloEur,
                        avg7Eur = pair.card.avg7Eur,
                        avgHoloEur = pair.card.avgHoloEur,
                        lowEur = pair.card.lowEur,
                        lowHoloEur = pair.card.lowHoloEur,
                        manualPricePln = pair.card.manualPricePln,
                        cardmarketProductId = pair.card.cardmarketProductId,
                        tcgplayerProductId = pair.card.tcgplayerProductId,
                        tcgMarketUsd = pair.card.tcgMarketUsd,
                        tcgMarketHoloUsd = pair.card.tcgMarketHoloUsd,
                        preferredPriceSource = pair.card.preferredPriceSource,
                        variant = pair.item.variant,
                        condition = pair.item.condition,
                        quantity = pair.item.quantity,
                        purchasePricePln = pair.item.purchasePricePln,
                        addedAt = pair.item.addedAt,
                        language = pair.card.language,
                        apiCardId = pair.card.effectiveApiCardId()
                    )
                },
                sealedItems = sealedItems.map { pair ->
                    BackupSealedItemDto(
                        sealedId = pair.sealed.sealedId,
                        setId = pair.sealed.setId,
                        setName = pair.sealed.setName.trim().ifEmpty { "Custom" },
                        setCode = pair.sealed.setCode,
                        name = pair.sealed.name,
                        imageUrl = null,
                        trendEur = pair.sealed.trendEur,
                        avg7Eur = pair.sealed.avg7Eur,
                        lowEur = pair.sealed.lowEur,
                        manualPricePln = pair.sealed.manualPricePln,
                        cardmarketProductId = pair.sealed.cardmarketProductId,
                        tcgplayerProductId = pair.sealed.tcgplayerProductId,
                        tcgMarketUsd = pair.sealed.tcgMarketUsd,
                        preferredPriceSource = pair.sealed.preferredPriceSource,
                        condition = pair.item.condition,
                        quantity = pair.item.quantity,
                        purchasePricePln = pair.item.purchasePricePln,
                        addedAt = pair.item.addedAt,
                        language = pair.sealed.language
                    )
                },
                snapshots = snapshots.map { s ->
                    BackupSnapshotDto(
                        dateKey = s.dateKey,
                        totalValuePln = s.totalValuePln,
                        totalValueEur = s.totalValueEur,
                        totalCostPln = s.totalCostPln,
                        eurPlnRate = s.eurPlnRate,
                        totalCardsCount = s.totalCardsCount,
                        recordedAt = s.recordedAt,
                        totalValueLowPln = s.totalValueLowPln,
                        totalValueLowEur = s.totalValueLowEur,
                        priceSource = s.priceSource
                    )
                },
                itemSnapshots = emptyList(),
                customSets = customSetsMap.values.toList()
            )
            val json = backupManager.serialize(payload)
            backupManager.writeToUri(context, uri, json).map { items.size + sealedItems.size }
        }
    }

    suspend fun exportAllPriceHistoryToUri(context: Context, uri: Uri): Result<Pair<Int, Int>> {
        return withContext(Dispatchers.IO) {
            val prefs = preferences.getSnapshot()
            val portfolioSnaps = snapshotDao.getAllSnapshotsOnce()
            val itemSnaps = itemPriceSnapshotDao?.getAllSnapshotsOnce().orEmpty()
            val cardsById = cardCatalogDao.getAllCardsOnce().associateBy { it.cardId }
            val sealedById = sealedProductDao.getAllSealedOnce().associateBy { it.sealedId }

            val enrichedItems = itemSnaps.map { snap ->
                if (snap.itemType == "card") {
                    val card = cardsById[snap.itemId]
                    PriceHistoryItemSnapshotDto(
                        itemType = snap.itemType,
                        itemId = snap.itemId,
                        name = card?.name,
                        setId = card?.setId,
                        setName = card?.setName,
                        displayNumber = card?.displayNumber,
                        language = card?.language,
                        cardmarketProductId = card?.cardmarketProductId,
                        dateKey = snap.dateKey,
                        pricePln = snap.pricePln,
                        avgPricePln = snap.avgPricePln,
                        lowPricePln = snap.lowPricePln,
                        avgHoloPricePln = snap.avgHoloPricePln,
                        lowHoloPricePln = snap.lowHoloPricePln,
                        manualPricePln = snap.manualPricePln,
                        eurPlnRate = snap.eurPlnRate,
                        recordedAt = snap.recordedAt
                    )
                } else {
                    val sealed = sealedById[snap.itemId]
                    PriceHistoryItemSnapshotDto(
                        itemType = snap.itemType,
                        itemId = snap.itemId,
                        name = sealed?.name,
                        setId = sealed?.setId,
                        setName = sealed?.setName,
                        displayNumber = sealed?.setCode,
                        language = sealed?.language,
                        cardmarketProductId = sealed?.cardmarketProductId,
                        dateKey = snap.dateKey,
                        pricePln = snap.pricePln,
                        avgPricePln = snap.avgPricePln,
                        lowPricePln = snap.lowPricePln,
                        avgHoloPricePln = snap.avgHoloPricePln,
                        lowHoloPricePln = snap.lowHoloPricePln,
                        manualPricePln = snap.manualPricePln,
                        eurPlnRate = snap.eurPlnRate,
                        recordedAt = snap.recordedAt
                    )
                }
            }
            val portfolioDtos = portfolioSnaps.map { s ->
                BackupSnapshotDto(
                    dateKey = s.dateKey,
                    totalValuePln = s.totalValuePln,
                    totalValueEur = s.totalValueEur,
                    totalCostPln = s.totalCostPln,
                    eurPlnRate = s.eurPlnRate,
                    totalCardsCount = s.totalCardsCount,
                    recordedAt = s.recordedAt,
                    totalValueLowPln = s.totalValueLowPln,
                    totalValueLowEur = s.totalValueLowEur
                )
            }
            backupManager.writePriceHistoryStreamToUri(
                context = context,
                uri = uri,
                eurPlnRate = prefs.eurPlnRate,
                portfolioSnapshots = portfolioDtos,
                itemSnapshots = enrichedItems
            ).map { enrichedItems.size to portfolioDtos.size }
        }
    }

    suspend fun importAllPriceHistoryFromUri(
        context: Context,
        uri: Uri,
        overwriteExistingPortfolioDays: Boolean
    ): Result<PriceHistoryImportStats> = withContext(Dispatchers.IO) {
        val itemDao = itemPriceSnapshotDao
            ?: return@withContext Result.failure(IllegalStateException("Baza historii cen nie jest dostępna."))

        val allCards = cardCatalogDao.getAllCardsOnce()
        val allSealed = sealedProductDao.getAllSealedOnce()
        val cardIdsSet = allCards.mapTo(HashSet(allCards.size)) { it.cardId }
        val sealedIdsSet = allSealed.mapTo(HashSet(allSealed.size)) { it.sealedId }
        val cardsByPid = allCards.filter { it.cardmarketProductId != null }
            .groupBy { it.cardmarketProductId!! }
        val sealedByPid = allSealed.filter { it.cardmarketProductId != null }
            .groupBy { it.cardmarketProductId!! }

        val ownedCards = collectionDao.getCollectionWithCardsOnce()
            .filterNot { !it.card.cardId.startsWith("custom_") && it.card.language.lowercase().startsWith("zh") }
        val ownedSealed = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
            .orEmpty()
            .filterNot { !it.sealed.sealedId.startsWith("custom_sealed_") && it.sealed.language.lowercase().startsWith("zh") }
        val ownedCardIds = ownedCards.mapTo(HashSet(ownedCards.size)) { it.card.cardId }
        val ownedSealedIds = ownedSealed.mapTo(HashSet(ownedSealed.size)) { it.sealed.sealedId }

        val importedPortfolioSnaps = ArrayList<PortfolioSnapshotEntity>()
        // Keep in-memory snapshots ONLY for currently owned items so portfolio backfill uses minimal RAM
        val ownedItemSnapsByDate = HashMap<String, MutableMap<String, ItemPriceSnapshotEntity>>()
        val rateByDate = HashMap<String, Double>()
        var importedItemCount = 0

        val readResult = backupManager.readPriceHistoryStreamFromUri(
            context = context,
            uri = uri,
            batchSize = 500,
            onPortfolioSnapshot = { dto ->
                importedPortfolioSnaps.add(dto.toEntity())
            },
            onItemBatch = { batch ->
                val entities = ArrayList<ItemPriceSnapshotEntity>(batch.size)
                for (dto in batch) {
                    val isCard = dto.itemType == "card"
                    val resolvedId = if (isCard) {
                        when {
                            dto.itemId in cardIdsSet -> dto.itemId
                            dto.cardmarketProductId != null -> {
                                val candidates = cardsByPid[dto.cardmarketProductId].orEmpty()
                                candidates.firstOrNull {
                                    dto.language != null && it.language.equals(dto.language, ignoreCase = true)
                                }?.cardId ?: candidates.firstOrNull()?.cardId ?: dto.itemId
                            }
                            else -> dto.itemId
                        }
                    } else {
                        when {
                            dto.itemId in sealedIdsSet -> dto.itemId
                            dto.cardmarketProductId != null -> {
                                val candidates = sealedByPid[dto.cardmarketProductId].orEmpty()
                                candidates.firstOrNull {
                                    dto.language != null && it.language.equals(dto.language, ignoreCase = true)
                                }?.sealedId ?: candidates.firstOrNull()?.sealedId ?: dto.itemId
                            }
                            else -> dto.itemId
                        }
                    }
                    val entity = ItemPriceSnapshotEntity(
                        itemType = if (isCard) "card" else "sealed",
                        itemId = resolvedId,
                        dateKey = dto.dateKey,
                        pricePln = dto.pricePln,
                        eurPlnRate = dto.eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30,
                        recordedAt = dto.recordedAt,
                        avgPricePln = dto.avgPricePln?.takeIf { it > 0.0 },
                        lowPricePln = dto.lowPricePln?.takeIf { it > 0.0 },
                        avgHoloPricePln = dto.avgHoloPricePln?.takeIf { it > 0.0 },
                        lowHoloPricePln = dto.lowHoloPricePln?.takeIf { it > 0.0 },
                        manualPricePln = dto.manualPricePln?.takeIf { it > 0.0 }
                    )
                    entities.add(entity)
                    if (entity.eurPlnRate in 2.5..8.0 && !rateByDate.containsKey(entity.dateKey)) {
                        rateByDate[entity.dateKey] = entity.eurPlnRate
                    }
                    if ((isCard && resolvedId in ownedCardIds) || (!isCard && resolvedId in ownedSealedIds)) {
                        val dayMap = ownedItemSnapsByDate.getOrPut(entity.dateKey) { HashMap() }
                        dayMap[ItemPriceTrend.key(entity.itemType, entity.itemId)] = entity
                    }
                }
                if (entities.isNotEmpty()) {
                    if (database != null) {
                        database.withTransaction { itemDao.upsertAll(entities) }
                    } else {
                        itemDao.upsertAll(entities)
                    }
                    importedItemCount += entities.size
                }
            }
        )
        if (readResult.isFailure) {
            return@withContext Result.failure(readResult.exceptionOrNull() ?: IllegalStateException("Błąd odczytu pliku."))
        }

        // Enrich main portfolio chart (portfolio_snapshots)
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val existingPortfolioDates = snapshotDao.getAllSnapshotsOnce()
            .mapTo(HashSet()) { it.dateKey }
        val portfolioToUpsert = LinkedHashMap<String, PortfolioSnapshotEntity>()

        // Step A: import portfolioSnapshots from the JSON file (respecting overwrite choice)
        for (snap in importedPortfolioSnaps) {
            val canWrite = overwriteExistingPortfolioDays || snap.dateKey !in existingPortfolioDates
            if (canWrite && (overwriteExistingPortfolioDays || snap.dateKey != todayKey)) {
                portfolioToUpsert[snap.dateKey] = snap
            }
        }

        // Step B: reconstruct historical portfolio values from imported module prices for owned collection
        val hasOwned = ownedCards.isNotEmpty() || ownedSealed.isNotEmpty()
        if (hasOwned && ownedItemSnapsByDate.isNotEmpty()) {
            val defaultRate = preferences.getSnapshot().eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30
            val sortedDates = ownedItemSnapsByDate.keys.sorted()
            val lastKnownSnapByItem = HashMap<String, ItemPriceSnapshotEntity>()
            val totalCostPln = ownedCards.sumOf { it.item.purchasePricePln.coerceAtLeast(0.0) * it.item.quantity } +
                ownedSealed.sumOf { it.item.purchasePricePln.coerceAtLeast(0.0) * it.item.quantity }
            val totalCount = ownedCards.sumOf { it.item.quantity } + ownedSealed.sumOf { it.item.quantity }

            for (dateKey in sortedDates) {
                val dayMap = ownedItemSnapsByDate[dateKey].orEmpty()
                for ((k, v) in dayMap) {
                    lastKnownSnapByItem[k] = v
                }
                if (dateKey == todayKey) continue
                val alreadyExists = dateKey in existingPortfolioDates || dateKey in portfolioToUpsert
                if (alreadyExists && !overwriteExistingPortfolioDays) continue

                val dayRate = rateByDate[dateKey] ?: defaultRate
                var totalAvgPln = 0.0
                var totalLowPln = 0.0

                for (row in ownedCards) {
                    val variant = runCatching { CardVariant.valueOf(row.item.variant) }
                        .getOrDefault(CardVariant.NORMAL)
                    val isHolo = variant == CardVariant.HOLO ||
                        variant == CardVariant.REVERSE_HOLO ||
                        variant == CardVariant.FIRST_EDITION
                    val snap = lastKnownSnapByItem[ItemPriceTrend.key("card", row.card.cardId)]
                    val unitAvg = if (snap != null) {
                        (snap.manualPricePln?.takeIf { it > 0.0 }
                            ?: resolveSnapshotPriceForMetric(snap, CardmarketPriceType.AVG, isHolo))
                    } else {
                        row.card.effectiveUnitPricePln(variant, dayRate, CardmarketPriceType.AVG)
                    } ?: 0.0
                    val unitLow = if (snap != null) {
                        (snap.manualPricePln?.takeIf { it > 0.0 }
                            ?: resolveSnapshotPriceForMetric(snap, CardmarketPriceType.LOW, isHolo))
                    } else {
                        row.card.effectiveUnitPricePln(variant, dayRate, CardmarketPriceType.LOW)
                    } ?: unitAvg
                    totalAvgPln += unitAvg * row.item.quantity
                    totalLowPln += unitLow * row.item.quantity
                }

                for (row in ownedSealed) {
                    val snap = lastKnownSnapByItem[ItemPriceTrend.key("sealed", row.sealed.sealedId)]
                    val unitAvg = if (snap != null) {
                        (snap.manualPricePln?.takeIf { it > 0.0 }
                            ?: resolveSnapshotPriceForMetric(snap, CardmarketPriceType.AVG, isHolo = false))
                    } else {
                        row.sealed.effectiveUnitPricePln(dayRate, CardmarketPriceType.AVG)
                    } ?: 0.0
                    val unitLow = if (snap != null) {
                        (snap.manualPricePln?.takeIf { it > 0.0 }
                            ?: resolveSnapshotPriceForMetric(snap, CardmarketPriceType.LOW, isHolo = false))
                    } else {
                        row.sealed.effectiveUnitPricePln(dayRate, CardmarketPriceType.LOW)
                    } ?: unitAvg
                    totalAvgPln += unitAvg * row.item.quantity
                    totalLowPln += unitLow * row.item.quantity
                }

                if (totalAvgPln > 0.0 || totalLowPln > 0.0) {
                    portfolioToUpsert[dateKey] = PortfolioSnapshotEntity(
                        dateKey = dateKey,
                        totalValuePln = totalAvgPln,
                        totalValueEur = totalAvgPln / dayRate,
                        totalCostPln = totalCostPln,
                        eurPlnRate = dayRate,
                        totalCardsCount = totalCount,
                        recordedAt = System.currentTimeMillis(),
                        totalValueLowPln = totalLowPln,
                        totalValueLowEur = totalLowPln / dayRate
                    )
                }
            }
        }

        if (portfolioToUpsert.isNotEmpty()) {
            val list = portfolioToUpsert.values.toList()
            if (database != null) {
                database.withTransaction { snapshotDao.upsertSnapshots(list) }
            } else {
                snapshotDao.upsertSnapshots(list)
            }
        }

        Result.success(
            PriceHistoryImportStats(
                importedItemSnapshots = importedItemCount,
                importedPortfolioSnapshots = importedPortfolioSnaps.size,
                updatedPortfolioDays = portfolioToUpsert.size
            )
        )
    }

    suspend fun importBackupFromUri(context: Context, uri: Uri, replaceExisting: Boolean): Result<Int> {
        return withContext(Dispatchers.IO) {
            val parsed = backupManager.readFromUri(context, uri).getOrElse {
                return@withContext Result.failure(it)
            }
            if (replaceExisting) {
                collectionDao.clearCollection()
                sealedCollectionDao?.clearSealedCollection()
                snapshotDao.clearSnapshots()
            }
            val validItems = parsed.items
            val existingCardsById = if (validItems.isNotEmpty()) {
                cardCatalogDao.getCardsByIdsOnce(validItems.map { it.cardId }.distinct())
                    .associateBy { it.cardId }
            } else {
                emptyMap()
            }
            val catalogCardsWithPid = if (validItems.any { !it.cardId.startsWith("custom_") }) {
                cardCatalogDao.getAllCardsWithProductIdOnce()
            } else {
                emptyList()
            }
            val catalogByPid = catalogCardsWithPid
                .filter { it.cardmarketProductId != null }
                .groupBy { it.cardmarketProductId!! }
            val catalogByLangApiName = catalogCardsWithPid.groupBy {
                "${it.language.lowercase()}|${it.effectiveApiCardId().lowercase()}|${it.name.trim().lowercase()}"
            }
            val catalogByLangSetNumName = catalogCardsWithPid.groupBy {
                "${it.language.lowercase()}|${it.setName.trim().lowercase()}|${it.localId.trim().trimStart('0').lowercase()}|${it.name.trim().lowercase()}"
            }

            val resolvedCardIds = HashMap<String, String>()
            val catalogCardsToUpsert = LinkedHashMap<String, CardCatalogEntity>()
            for (dto in validItems) {
                val isCustom = dto.cardId.startsWith("custom_")
                val exact = existingCardsById[dto.cardId]
                val matchedCatalog: CardCatalogEntity? = if (isCustom) {
                    exact
                } else if (exact != null && !exact.imageUrl.isNullOrBlank()) {
                    exact
                } else {
                    val lang = dto.language.ifBlank { "en" }.lowercase()
                    val apiId = dto.apiCardId.ifBlank { dto.cardId }.lowercase()
                    val nameKey = dto.name.trim().lowercase()
                    val setKey = dto.setName.trim().lowercase()
                    val numKey = dto.localId.trim().trimStart('0').lowercase()
                    val byPid = dto.cardmarketProductId?.takeIf { it > 0L }?.let { pid ->
                        catalogByPid[pid]?.firstOrNull {
                            it.language.equals(lang, ignoreCase = true) && !it.imageUrl.isNullOrBlank()
                        } ?: catalogByPid[pid]?.firstOrNull { !it.imageUrl.isNullOrBlank() }
                    }
                    byPid
                        ?: catalogByLangApiName["$lang|$apiId|$nameKey"]?.firstOrNull { !it.imageUrl.isNullOrBlank() }
                        ?: catalogByLangSetNumName["$lang|$setKey|$numKey|$nameKey"]?.firstOrNull { !it.imageUrl.isNullOrBlank() }
                        ?: exact
                }

                if (matchedCatalog != null && !isCustom) {
                    resolvedCardIds[dto.cardId] = matchedCatalog.cardId
                    val backupManualPrice = dto.manualPricePln?.takeIf { it > 0.0 }
                    val backupPreferred = dto.preferredPriceSource
                    val needsUpdate = (backupManualPrice != null && matchedCatalog.manualPricePln != backupManualPrice) ||
                        (backupPreferred != null && matchedCatalog.preferredPriceSource != backupPreferred)
                    if (needsUpdate) {
                        catalogCardsToUpsert[matchedCatalog.cardId] = matchedCatalog.copy(
                            manualPricePln = backupManualPrice ?: matchedCatalog.manualPricePln,
                            preferredPriceSource = backupPreferred ?: matchedCatalog.preferredPriceSource
                        )
                    }
                } else {
                    val entity = dto.toCatalogEntity()
                    val keptImage = exact?.imageUrl?.takeIf { it.isNotBlank() } ?: entity.imageUrl
                    catalogCardsToUpsert[entity.cardId] = entity.copy(imageUrl = keptImage)
                    resolvedCardIds[dto.cardId] = entity.cardId
                }
            }
            if (catalogCardsToUpsert.isNotEmpty()) {
                cardCatalogDao.upsertCards(catalogCardsToUpsert.values.toList())
            }
            val collectionItems = validItems.map { dto ->
                val targetId = resolvedCardIds[dto.cardId] ?: dto.cardId
                dto.toCollectionEntity().copy(cardId = targetId)
            }.distinctBy { Triple(it.cardId, it.variant, it.addedAt) }
            if (collectionItems.isNotEmpty()) {
                collectionDao.insertItems(collectionItems)
            }

            val validSealed = parsed.sealedItems
            val existingSealedById = if (validSealed.isNotEmpty()) {
                sealedProductDao.getSealedByIdsOnce(validSealed.map { it.sealedId }.distinct())
                    .associateBy { it.sealedId }
            } else {
                emptyMap()
            }
            val catalogSealedWithPid = if (validSealed.any { !it.sealedId.startsWith("custom_sealed_") }) {
                sealedProductDao.getAllSealedWithProductIdOnce()
            } else {
                emptyList()
            }
            val sealedByPid = catalogSealedWithPid
                .filter { it.cardmarketProductId != null }
                .groupBy { it.cardmarketProductId!! }
            val sealedByLangSetName = catalogSealedWithPid.groupBy {
                "${it.language.lowercase()}|${it.setName.trim().lowercase()}|${it.name.trim().lowercase()}"
            }

            val resolvedSealedIds = HashMap<String, String>()
            val sealedCatalogToUpsert = LinkedHashMap<String, SealedProductEntity>()
            for (dto in validSealed) {
                val isCustom = dto.sealedId.startsWith("custom_sealed_")
                val exact = existingSealedById[dto.sealedId]
                val matchedSealed: SealedProductEntity? = if (isCustom) {
                    exact
                } else if (exact != null && !exact.imageUrl.isNullOrBlank()) {
                    exact
                } else {
                    val lang = dto.language.ifBlank { "en" }.lowercase()
                    val byPid = dto.cardmarketProductId?.takeIf { it > 0L }?.let { pid ->
                        sealedByPid[pid]?.firstOrNull { !it.imageUrl.isNullOrBlank() }
                    }
                    byPid
                        ?: sealedByLangSetName["$lang|${dto.setName.trim().lowercase()}|${dto.name.trim().lowercase()}"]
                            ?.firstOrNull { !it.imageUrl.isNullOrBlank() }
                        ?: exact
                }

                if (matchedSealed != null && !isCustom) {
                    resolvedSealedIds[dto.sealedId] = matchedSealed.sealedId
                    val backupManualPrice = dto.manualPricePln?.takeIf { it > 0.0 }
                    val backupPreferred = dto.preferredPriceSource
                    val needsUpdate = (backupManualPrice != null && matchedSealed.manualPricePln != backupManualPrice) ||
                        (backupPreferred != null && matchedSealed.preferredPriceSource != backupPreferred)
                    if (needsUpdate) {
                        sealedCatalogToUpsert[matchedSealed.sealedId] = matchedSealed.copy(
                            manualPricePln = backupManualPrice ?: matchedSealed.manualPricePln,
                            preferredPriceSource = backupPreferred ?: matchedSealed.preferredPriceSource
                        )
                    }
                } else {
                    val entity = dto.toSealedProductEntity()
                    val keptImage = exact?.imageUrl?.takeIf { it.isNotBlank() } ?: entity.imageUrl
                    sealedCatalogToUpsert[entity.sealedId] = entity.copy(imageUrl = keptImage)
                    resolvedSealedIds[dto.sealedId] = entity.sealedId
                }
            }
            if (sealedCatalogToUpsert.isNotEmpty()) {
                sealedProductDao.upsertSealedProducts(sealedCatalogToUpsert.values.toList())
            }
            val sealedCollectionItems = validSealed.map { dto ->
                val targetId = resolvedSealedIds[dto.sealedId] ?: dto.sealedId
                dto.toSealedCollectionEntity().copy(sealedId = targetId)
            }.distinctBy { Triple(it.sealedId, it.condition, it.addedAt) }
            if (sealedCollectionItems.isNotEmpty() && sealedCollectionDao != null) {
                val writeSealed: suspend () -> Unit = {
                    sealedCollectionItems.forEach { item ->
                        sealedCollectionDao.insertItem(item)
                    }
                }
                if (database != null) {
                    database.withTransaction { writeSealed() }
                } else {
                    writeSealed()
                }
            }

            val snapshots = parsed.snapshots.map { it.toEntity() }
            if (snapshots.isNotEmpty()) {
                snapshotDao.upsertSnapshots(snapshots)
            }

            if (parsed.itemSnapshots.isNotEmpty() && itemPriceSnapshotDao != null) {
                val restoredItemSnaps = parsed.itemSnapshots.mapNotNull { dto ->
                    val type = dto.itemType.lowercase().trim()
                    if (type != "card" && type != "sealed") return@mapNotNull null
                    val mappedId = if (type == "card") {
                        resolvedCardIds[dto.itemId] ?: dto.itemId
                    } else {
                        resolvedSealedIds[dto.itemId] ?: dto.itemId
                    }
                    if (mappedId.isBlank() || dto.dateKey.isBlank()) return@mapNotNull null
                    ItemPriceSnapshotEntity(
                        itemType = type,
                        itemId = mappedId,
                        dateKey = dto.dateKey,
                        pricePln = dto.pricePln,
                        eurPlnRate = dto.eurPlnRate,
                        recordedAt = dto.recordedAt,
                        avgPricePln = dto.avgPricePln,
                        lowPricePln = dto.lowPricePln,
                        avgHoloPricePln = dto.avgHoloPricePln,
                        lowHoloPricePln = dto.lowHoloPricePln,
                        manualPricePln = dto.manualPricePln,
                        priceSource = dto.priceSource.ifBlank { "CARDMARKET" }
                    )
                }
                if (restoredItemSnaps.isNotEmpty()) {
                    val writeItemSnaps: suspend () -> Unit = {
                        restoredItemSnaps.chunked(500).forEach { chunk ->
                            itemPriceSnapshotDao.upsertAll(chunk)
                        }
                    }
                    if (database != null) {
                        database.withTransaction { writeItemSnaps() }
                    } else {
                        writeItemSnaps()
                    }
                }
            }

            val restoredCustomSetsMap = LinkedHashMap<String, CustomSetEntry>()
            parsed.customSets.forEach { cs ->
                val cleanName = cs.name.trim()
                if (cleanName.isNotEmpty() && !cleanName.equals("Custom", ignoreCase = true)) {
                    restoredCustomSetsMap[cleanName.lowercase()] = CustomSetEntry(cleanName, cs.language)
                }
            }
            validItems.filter { it.cardId.startsWith("custom_") }.forEach { dto ->
                val cleanName = dto.setName.trim()
                if (cleanName.isNotEmpty() && !cleanName.equals("Custom", ignoreCase = true)) {
                    restoredCustomSetsMap.putIfAbsent(cleanName.lowercase(), CustomSetEntry(cleanName, dto.language))
                }
            }
            validSealed.filter { it.sealedId.startsWith("custom_sealed_") }.forEach { dto ->
                val cleanName = dto.setName.trim()
                if (cleanName.isNotEmpty() && !cleanName.equals("Custom", ignoreCase = true)) {
                    restoredCustomSetsMap.putIfAbsent(cleanName.lowercase(), CustomSetEntry(cleanName, dto.language))
                }
            }
            val restoredCustomSets = restoredCustomSetsMap.values.toList()
            if (restoredCustomSets.isNotEmpty() || replaceExisting) {
                preferences.restoreCustomSetsFromBackup(
                    customSets = restoredCustomSets,
                    replaceExisting = replaceExisting
                )
            }
            healOwnedCardsMetadataFromCatalog()
            syncItemLanguagesFromSets()
            recordTodaySnapshot()
            repoScope.launch { syncHistoricalCardmarketPricesForCollection() }
            Result.success(collectionItems.size + sealedCollectionItems.size)
        }
    }

    suspend fun ensureTodaySnapshotIfHasCards() {
        withContext(Dispatchers.IO) {
            if (collectionDao.getOwnedCardIds().isNotEmpty()) {
                recordTodaySnapshot()
            }
        }
    }

    private suspend fun refreshBackfilledPortfolioSnapshots(
        ownedCards: List<CollectionItemWithCard>,
        ownedSealed: List<SealedCollectionItemWithProduct>,
        todayKey: String,
        eurPlnRateFallback: Double,
        usdPlnRate: Double,
        nowMs: Long
    ) {
        val itemDao = itemPriceSnapshotDao ?: return
        val zone = java.time.ZoneId.systemDefault()
        val allCmPortfolio = snapshotDao.getSnapshotsForSourceOnce("CARDMARKET")
        val existingCmByDate = allCmPortfolio.associateBy { it.dateKey }
        val backfilledDates = allCmPortfolio
            .filter { snap ->
                if (snap.dateKey >= todayKey) return@filter false
                val recordedDate = runCatching {
                    java.time.Instant.ofEpochMilli(snap.recordedAt).atZone(zone).toLocalDate().toString()
                }.getOrNull() ?: return@filter false
                // Only refresh past days that were synthesized/backfilled AFTER that date (never real historical days)
                recordedDate > snap.dateKey
            }
            .map { it.dateKey }
            .toMutableSet()

        // Also synthesize any missing past portfolio dates that already exist in item_price_snapshots
        if (ownedCards.isNotEmpty() || ownedSealed.isNotEmpty()) {
            val itemDates = itemDao.getDateCountsForSourceOnce("CARDMARKET")
                .map { it.dateKey }
                .distinct()
            for (dateKey in itemDates) {
                if (dateKey < todayKey && dateKey !in existingCmByDate) {
                    backfilledDates.add(dateKey)
                }
            }
        }
        if (backfilledDates.isEmpty()) return

        val cardIds = ownedCards.map { it.card.cardId }.distinct()
        val sealedIds = ownedSealed.map { it.sealed.sealedId }.distinct()
        val totalCostPln = ownedCards.sumOf { it.item.purchasePricePln * it.item.quantity.coerceAtLeast(1) } +
            ownedSealed.sumOf { it.item.purchasePricePln * it.item.quantity.coerceAtLeast(1) }
        val totalCount = ownedCards.sumOf { it.item.quantity.coerceAtLeast(1) } +
            ownedSealed.sumOf { it.item.quantity.coerceAtLeast(1) }

        for (dateKey in backfilledDates.sorted()) {
            val pastSnap = existingCmByDate[dateKey]
            val cardSnapsById = if (cardIds.isNotEmpty()) {
                cardIds.chunked(400).flatMap { chunk ->
                    itemDao.getSnapshotsForItemsOnDateOnce("card", dateKey, chunk, "CARDMARKET")
                }.associateBy { it.itemId }
            } else {
                emptyMap()
            }
            val sealedSnapsById = if (sealedIds.isNotEmpty()) {
                sealedIds.chunked(400).flatMap { chunk ->
                    itemDao.getSnapshotsForItemsOnDateOnce("sealed", dateKey, chunk, "CARDMARKET")
                }.associateBy { it.itemId }
            } else {
                emptyMap()
            }
            if (pastSnap == null && cardSnapsById.isEmpty() && sealedSnapsById.isEmpty()) continue

            val storedItemRate = (cardSnapsById.values.firstOrNull()?.eurPlnRate
                ?: sealedSnapsById.values.firstOrNull()?.eurPlnRate)
                ?.takeIf { it in 2.5..8.0 }
            val dayRate = pastSnap?.eurPlnRate?.takeIf { it in 2.5..8.0 }
                ?: storedItemRate
                ?: eurPlnRateFallback

            var dayTotalPln = 0.0
            for (row in ownedCards) {
                val qty = row.item.quantity.coerceAtLeast(1)
                val variant = runCatching { CardVariant.valueOf(row.item.variant) }.getOrDefault(CardVariant.NORMAL)
                val isHolo = variant == CardVariant.HOLO || variant == CardVariant.REVERSE_HOLO || variant == CardVariant.FIRST_EDITION
                val hasExplicitSource = !row.card.preferredPriceSource.isNullOrBlank()
                val manualPln = if (!hasExplicitSource) row.card.manualPricePln?.takeIf { it > 0.0 } else null
                val snap = cardSnapsById[row.card.cardId]
                val useDedicatedHolo = isHolo && (row.card.avgHoloEur ?: 0.0) > 0.0
                val snapPln = if (useDedicatedHolo) {
                    snap?.avgHoloPricePln?.takeIf { it > 0.0 } ?: snap?.avgPricePln?.takeIf { it > 0.0 }
                } else {
                    snap?.avgPricePln?.takeIf { it > 0.0 } ?: snap?.avgHoloPricePln?.takeIf { it > 0.0 }
                }
                val unitPln = manualPln
                    ?: snapPln
                    ?: row.card.effectiveUnitPricePln(variant, dayRate, CardmarketPriceType.AVG, usdPlnRate, MarketPriceSource.CARDMARKET)
                    ?: 0.0
                dayTotalPln += unitPln * qty
            }
            for (row in ownedSealed) {
                val qty = row.item.quantity.coerceAtLeast(1)
                val hasExplicitSource = !row.sealed.preferredPriceSource.isNullOrBlank()
                val manualPln = if (!hasExplicitSource) row.sealed.manualPricePln?.takeIf { it > 0.0 } else null
                val snapPln = sealedSnapsById[row.sealed.sealedId]?.avgPricePln?.takeIf { it > 0.0 }
                val unitPln = manualPln
                    ?: snapPln
                    ?: row.sealed.effectiveUnitPricePln(dayRate, CardmarketPriceType.AVG, usdPlnRate, MarketPriceSource.CARDMARKET)
                    ?: 0.0
                dayTotalPln += unitPln * qty
            }
            if (dayTotalPln > 0.0) {
                snapshotDao.upsertSnapshot(
                    pastSnap?.copy(
                        totalValuePln = dayTotalPln,
                        totalValueEur = dayTotalPln / dayRate,
                        totalCostPln = totalCostPln,
                        totalCardsCount = totalCount,
                        eurPlnRate = dayRate,
                        recordedAt = nowMs
                    ) ?: PortfolioSnapshotEntity(
                        dateKey = dateKey,
                        totalValuePln = dayTotalPln,
                        totalValueEur = dayTotalPln / dayRate,
                        totalCostPln = totalCostPln,
                        eurPlnRate = dayRate,
                        totalCardsCount = totalCount,
                        recordedAt = nowMs,
                        priceSource = "CARDMARKET"
                    )
                )
            }
        }
    }

    suspend fun recordTodaySnapshot(
        overrideRate: Double? = null,
        overrideUsdRate: Double? = null
    ) {
        snapshotMutex.lock()
        try {
            recordTodaySnapshotInternal(overrideRate, overrideUsdRate)
        } finally {
            snapshotMutex.unlock()
        }
    }

    private suspend fun recordTodaySnapshotInternal(
        overrideRate: Double? = null,
        overrideUsdRate: Double? = null
    ) {
        val prefs = preferences.getSnapshot()
        val globalSource = MarketPriceSource.fromRaw(prefs.priceSourceMode)
        val items = collectionDao.getCollectionWithCardsOnce()
        val sealedItems = sealedCollectionDao?.getSealedCollectionWithProductsOnce().orEmpty()
        val hasPortfolioData = items.isNotEmpty() || sealedItems.isNotEmpty() || snapshotDao.getAllSnapshotsOnce().isNotEmpty()
        // When TCGplayer is selected globally, record historical item prices ONLY for items in the user's collection
        val recordAllCatalog = prefs.recordAllCatalogPricesHistory && globalSource == MarketPriceSource.CARDMARKET
        if (!hasPortfolioData && !recordAllCatalog) {
            return
        }
        val eurPlnRate = overrideRate
            ?: prefs.eurPlnRate.takeIf { it in 2.5..8.0 }
            ?: 4.30
        val usdPlnRate = overrideUsdRate
            ?: prefs.usdPlnRate.takeIf { it in 2.0..8.0 }
            ?: 4.10
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nowMs = System.currentTimeMillis()

        if (hasPortfolioData) {
            val summaryAvg = buildPortfolioSummary(items, sealedItems, eurPlnRate, CardmarketPriceType.AVG, usdPlnRate, globalSource)
            snapshotDao.upsertSnapshot(
                PortfolioSnapshotEntity(
                    dateKey = todayKey,
                    totalValuePln = summaryAvg.totalValuePln,
                    totalValueEur = summaryAvg.totalValueEur,
                    totalCostPln = summaryAvg.totalCostPln,
                    eurPlnRate = eurPlnRate,
                    totalCardsCount = summaryAvg.totalCopies + summaryAvg.sealedCopies,
                    recordedAt = nowMs,
                    priceSource = globalSource.name
                )
            )
            if (items.isNotEmpty() || sealedItems.isNotEmpty()) {
                refreshBackfilledPortfolioSnapshots(
                    ownedCards = items,
                    ownedSealed = sealedItems,
                    todayKey = todayKey,
                    eurPlnRateFallback = eurPlnRate,
                    usdPlnRate = usdPlnRate,
                    nowMs = nowMs
                )
            }
        }

        fun resolveCardSeriesPricesPln(card: CardCatalogEntity): Triple<Double?, Double?, String> {
            val src = card.resolveEffectivePriceSource(globalSource, CardVariant.NORMAL, CardmarketPriceType.AVG)
            return if (src == MarketPriceSource.TCGPLAYER) {
                val avgPln = card.tcgMarketUsd?.takeIf { it > 0.0 }?.times(usdPlnRate)
                val avgHoloPln = card.tcgMarketHoloUsd?.takeIf { it > 0.0 }?.times(usdPlnRate)
                Triple(avgPln, avgHoloPln, src.name)
            } else {
                val avgPln = card.avg7Eur?.takeIf { it > 0.0 }?.times(eurPlnRate)
                val avgHoloPln = card.avgHoloEur?.takeIf { it > 0.0 }?.times(eurPlnRate)
                Triple(avgPln, avgHoloPln, src.name)
            }
        }

        fun resolveSealedSeriesPricesPln(sealed: SealedProductEntity): Pair<Double?, String> {
            val src = sealed.resolveEffectivePriceSource(globalSource, CardmarketPriceType.AVG)
            val avgPln = if (src == MarketPriceSource.TCGPLAYER) {
                sealed.effectiveTcgplayerPriceUsd(CardmarketPriceType.AVG)?.times(usdPlnRate)?.takeIf { it > 0.0 }
            } else {
                sealed.effectiveMarketPriceEur(CardmarketPriceType.AVG)?.times(eurPlnRate)?.takeIf { it > 0.0 }
            }
            return avgPln to src.name
        }

        val itemDao = itemPriceSnapshotDao
        if (itemDao != null) {
            val recordedCardIds = HashSet<String>(items.size)
            val recordedSealedIds = HashSet<String>(sealedItems.size)
            val itemSnaps = ArrayList<ItemPriceSnapshotEntity>()

            items.distinctBy { it.card.cardId }.forEach { row ->
                val (avgPln, avgHoloPln, srcName) = resolveCardSeriesPricesPln(row.card)
                val manualPln = row.card.manualPricePln?.takeIf { it > 0.0 }
                val unitPln = manualPln ?: avgPln ?: avgHoloPln
                if (unitPln != null && unitPln > 0.0) {
                    recordedCardIds.add(row.card.cardId)
                    itemSnaps.add(
                        ItemPriceSnapshotEntity(
                            itemType = "card",
                            itemId = row.card.cardId,
                            dateKey = todayKey,
                            pricePln = unitPln,
                            eurPlnRate = eurPlnRate,
                            recordedAt = nowMs,
                            avgPricePln = avgPln,
                            lowPricePln = null,
                            avgHoloPricePln = avgHoloPln,
                            lowHoloPricePln = null,
                            manualPricePln = manualPln,
                            priceSource = srcName
                        )
                    )
                }
            }
            sealedItems.distinctBy { it.sealed.sealedId }.forEach { row ->
                val (avgPln, srcName) = resolveSealedSeriesPricesPln(row.sealed)
                val manualPln = row.sealed.manualPricePln?.takeIf { it > 0.0 }
                val unitPln = manualPln ?: avgPln
                if (unitPln != null && unitPln > 0.0) {
                    recordedSealedIds.add(row.sealed.sealedId)
                    itemSnaps.add(
                        ItemPriceSnapshotEntity(
                            itemType = "sealed",
                            itemId = row.sealed.sealedId,
                            dateKey = todayKey,
                            pricePln = unitPln,
                            eurPlnRate = eurPlnRate,
                            recordedAt = nowMs,
                            avgPricePln = avgPln,
                            lowPricePln = null,
                            manualPricePln = manualPln,
                            priceSource = srcName
                        )
                    )
                }
            }

            // Record daily AVG price history for ALL priced catalog cards & sealed products
            // (ONLY when global price source is CARDMARKET)
            if (recordAllCatalog) {
                val allPricedCards = cardCatalogDao.getAllPricedCardsOnce()
                for (card in allPricedCards) {
                    if (card.cardId in recordedCardIds) continue
                    val (avgPln, avgHoloPln, srcName) = resolveCardSeriesPricesPln(card)
                    val manualPln = card.manualPricePln?.takeIf { it > 0.0 }
                    val unitPln = avgPln ?: avgHoloPln ?: manualPln ?: continue
                    itemSnaps.add(
                        ItemPriceSnapshotEntity(
                            itemType = "card",
                            itemId = card.cardId,
                            dateKey = todayKey,
                            pricePln = unitPln,
                            eurPlnRate = eurPlnRate,
                            recordedAt = nowMs,
                            avgPricePln = avgPln,
                            lowPricePln = null,
                            avgHoloPricePln = avgHoloPln,
                            lowHoloPricePln = null,
                            manualPricePln = manualPln,
                            priceSource = srcName
                        )
                    )
                }

                val allPricedSealed = sealedProductDao.getAllPricedSealedOnce()
                for (sealed in allPricedSealed) {
                    if (sealed.sealedId in recordedSealedIds) continue
                    val (avgPln, srcName) = resolveSealedSeriesPricesPln(sealed)
                    val manualPln = sealed.manualPricePln?.takeIf { it > 0.0 }
                    val unitPln = avgPln ?: manualPln ?: continue
                    itemSnaps.add(
                        ItemPriceSnapshotEntity(
                            itemType = "sealed",
                            itemId = sealed.sealedId,
                            dateKey = todayKey,
                            pricePln = unitPln,
                            eurPlnRate = eurPlnRate,
                            recordedAt = nowMs,
                            avgPricePln = avgPln,
                            lowPricePln = null,
                            manualPricePln = manualPln,
                            priceSource = srcName
                        )
                    )
                }
            }

            if (itemSnaps.isNotEmpty()) {
                val writeBatch: suspend () -> Unit = {
                    itemSnaps.chunked(500).forEach { chunk ->
                        itemDao.upsertAll(chunk)
                    }
                }
                if (database != null) {
                    database.withTransaction { writeBatch() }
                } else {
                    writeBatch()
                }
            }
        }
    }

    private fun buildGroupedCards(
        items: List<CollectionItemWithCard>
    ): List<GroupedCollectionCard> {
        return items.groupBy { it.card.cardId }.values.map { group ->
            val card = group.first().card
            val entryDetails = group.map { row ->
                CollectionEntryDetail(item = row.item)
            }
            val totalQty = entryDetails.sumOf { it.item.quantity.coerceAtLeast(1) }
            val latestAddedAt = entryDetails.maxOfOrNull { it.item.addedAt } ?: 0L
            GroupedCollectionCard(
                card = card,
                entries = entryDetails,
                totalQuantity = totalQty,
                latestAddedAt = latestAddedAt
            )
        }.sortedByDescending { it.latestAddedAt }
    }

    private fun buildGroupedSealed(
        items: List<SealedCollectionItemWithProduct>
    ): List<GroupedCollectionSealed> {
        return items.groupBy { it.sealed.sealedId }.values.map { group ->
            val sealed = group.first().sealed
            val entries = group.map { it.item }.sortedByDescending { it.addedAt }
            val totalQty = entries.sumOf { it.quantity.coerceAtLeast(1) }
            val latestAddedAt = entries.maxOfOrNull { it.addedAt } ?: 0L
            GroupedCollectionSealed(
                sealed = sealed,
                entries = entries,
                totalQuantity = totalQty,
                latestAddedAt = latestAddedAt
            )
        }.sortedByDescending { it.latestAddedAt }
    }

    private fun buildPortfolioSummary(
        items: List<CollectionItemWithCard>,
        sealedItems: List<SealedCollectionItemWithProduct> = emptyList(),
        eurPlnRate: Double = 4.30,
        priceType: CardmarketPriceType = CardmarketPriceType.AVG,
        usdPlnRate: Double = 4.10,
        priceSource: MarketPriceSource = MarketPriceSource.CARDMARKET
    ): PortfolioSummary {
        var totalCopies = 0
        var totalValuePln = 0.0
        var totalCostPln = 0.0
        val rarityMap = mutableMapOf<String, Int>()
        val finishMap = mutableMapOf<CardVariant, Int>()
        val uniqueIds = mutableSetOf<String>()

        for (row in items) {
            val qty = row.item.quantity.coerceAtLeast(1)
            val variant = runCatching { CardVariant.valueOf(row.item.variant) }.getOrDefault(CardVariant.NORMAL)
            totalCopies += qty
            uniqueIds.add(row.card.cardId)

            val unitPln = row.card.effectiveUnitPricePln(
                variant = variant,
                eurPlnRate = eurPlnRate,
                priceType = priceType,
                usdPlnRate = usdPlnRate,
                priceSource = priceSource
            )
            if (unitPln != null && unitPln > 0.0) {
                totalValuePln += unitPln * qty
            }
            if (row.item.purchasePricePln > 0.0) {
                totalCostPln += row.item.purchasePricePln * qty
            }

            val bucket = row.card.normalizedRarityBucket()
            rarityMap[bucket] = (rarityMap[bucket] ?: 0) + qty
            finishMap[variant] = (finishMap[variant] ?: 0) + qty
        }

        var sealedCopies = 0
        val uniqueSealedIds = mutableSetOf<String>()
        for (row in sealedItems) {
            val qty = row.item.quantity.coerceAtLeast(1)
            sealedCopies += qty
            uniqueSealedIds.add(row.sealed.sealedId)
            val unitPln = row.sealed.effectiveUnitPricePln(
                eurPlnRate = eurPlnRate,
                priceType = priceType,
                usdPlnRate = usdPlnRate,
                priceSource = priceSource
            )
            if (unitPln != null) {
                totalValuePln += unitPln * qty
            }
            if (row.item.purchasePricePln > 0.0) {
                totalCostPln += row.item.purchasePricePln * qty
            }
        }

        val totalValueEur = if (eurPlnRate > 0.0) totalValuePln / eurPlnRate else 0.0

        val rarityBreakdown = rarityMap.entries
            .map { RarityBreakdownItem(it.key, it.value) }
            .sortedWith(
                compareBy<RarityBreakdownItem> { rarityDisplayPriority(it.rarity) }
                    .thenByDescending { it.count }
            )

        val finishBreakdown = finishMap.entries
            .map { FinishBreakdownItem(it.key, it.value) }
            .sortedByDescending { it.count }

        return PortfolioSummary(
            totalCopies = totalCopies,
            uniqueCards = uniqueIds.size,
            sealedCopies = sealedCopies,
            uniqueSealed = uniqueSealedIds.size,
            totalValuePln = totalValuePln,
            totalValueEur = totalValueEur,
            totalCostPln = totalCostPln,
            eurPlnRate = eurPlnRate,
            rarityBreakdown = rarityBreakdown,
            finishBreakdown = finishBreakdown
        )
    }

    suspend fun downloadHiResForCollection(context: Context): Result<com.example.data.remote.HiResDownloadSummary> {
        val targets = withContext(Dispatchers.IO) {
            val cardRows = collectionDao.getCollectionWithCardsOnce()
                .distinctBy { it.card.cardId }
                .map { row ->
                    com.example.data.remote.HiResCollectionTarget(
                        itemId = row.card.cardId,
                        isSealed = false,
                        tcgplayerId = row.card.tcgplayerProductId
                    )
                }
            val sealedRows = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
                .orEmpty()
                .distinctBy { it.sealed.sealedId }
                .map { row ->
                    com.example.data.remote.HiResCollectionTarget(
                        itemId = row.sealed.sealedId,
                        isSealed = true,
                        tcgplayerId = row.sealed.tcgplayerProductId
                    )
                }
            cardRows + sealedRows
        }
        return com.example.data.remote.HiResImageManager.downloadForCollection(
            context = context,
            targets = targets
        )
    }

    suspend fun setForceEmptyCollectionPreview(mode: String) {
        preferences.setForceEmptyCollectionPreview(mode)
        if (mode == "empty_vault") {
            ensureEmptySpotlightCardPicked(forceEvenIfOwned = true)
        }
    }

    suspend fun deleteAllHiResImages(context: Context): Int {
        return com.example.data.remote.HiResImageManager.deleteAll(context)
    }

    private fun downloadCollectrCustomImage(context: Context, itemId: String, rawUrl: String): String? {
        val url = rawUrl.trim().replace("\\u0026", "&")
        if (url.isEmpty() || !url.startsWith("http")) return null
        return runCatching {
            val dir = java.io.File(context.filesDir, "custom_cards").apply { mkdirs() }
            val outFile = java.io.File(dir, "$itemId.jpg")
            if (outFile.exists() && outFile.length() > 1024L) {
                return@runCatching outFile.absolutePath
            }
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 12000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) PokeVault/3.3")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.isEmpty()) return@runCatching null
                val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) {
                    try {
                        outFile.outputStream().use { fos ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fos)
                        }
                    } finally {
                        bmp.recycle()
                    }
                    outFile.absolutePath
                } else {
                    outFile.writeBytes(bytes)
                    outFile.absolutePath
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /**
     * Ensures every card and sealed product (including already-imported custom items and
     * catalog items whose set matches a known language) inherits the exact language of its set.
     */
    suspend fun syncItemLanguagesFromSets() = withContext(Dispatchers.IO) {
        val allSets = setDao.getAllSetsOnce()
        if (allSets.isEmpty()) return@withContext
        val setLangById = allSets.associate { it.setId to it.language.trim().lowercase() }
        val setLangByNormName = HashMap<String, String>(allSets.size * 2)
        for (s in allSets) {
            val lang = s.language.trim().lowercase()
            if (lang.isBlank()) continue
            val norm = com.example.data.remote.CollectrStrictMatcher.normalizeSetName(s.name)
            if (norm.isNotEmpty()) setLangByNormName.putIfAbsent(norm, lang)
            val rawLower = s.name.trim().lowercase()
            if (rawLower.isNotEmpty()) setLangByNormName.putIfAbsent(rawLower, lang)
        }

        val cardsToFix = ArrayList<CardCatalogEntity>()
        val ownedCards = collectionDao.getCollectionWithCardsOnce().map { it.card }.distinctBy { it.cardId }
        for (card in ownedCards) {
            val expectedLang = setLangById[card.setId]?.takeIf { it.isNotBlank() }
                ?: setLangByNormName[com.example.data.remote.CollectrStrictMatcher.normalizeSetName(card.setName)]
                ?: setLangByNormName[card.setName.trim().lowercase()]
            val newLang = if (!expectedLang.isNullOrBlank() && !card.language.trim().equals(expectedLang, ignoreCase = true)) {
                expectedLang
            } else {
                null
            }
            val clearCollectrManual = card.cardId.startsWith("custom_collectr_") &&
                (card.manualPricePln ?: 0.0) > 0.0 &&
                ((card.avg7Eur ?: 0.0) > 0.0 || (card.avgHoloEur ?: 0.0) > 0.0 || (card.trendEur ?: 0.0) > 0.0)
            if (newLang != null || clearCollectrManual) {
                cardsToFix.add(
                    card.copy(
                        language = newLang ?: card.language,
                        manualPricePln = if (clearCollectrManual) null else card.manualPricePln
                    )
                )
            }
        }
        if (cardsToFix.isNotEmpty()) {
            cardCatalogDao.upsertCards(cardsToFix)
        }

        val sealedToFix = ArrayList<SealedProductEntity>()
        val ownedSealed = sealedCollectionDao?.getSealedCollectionWithProductsOnce().orEmpty()
            .map { it.sealed }
            .distinctBy { it.sealedId }
        for (sealed in ownedSealed) {
            val expectedLang = setLangById[sealed.setId]?.takeIf { it.isNotBlank() }
                ?: setLangByNormName[com.example.data.remote.CollectrStrictMatcher.normalizeSetName(sealed.setName)]
                ?: setLangByNormName[sealed.setName.trim().lowercase()]
            val newLang = if (!expectedLang.isNullOrBlank() && !sealed.language.trim().equals(expectedLang, ignoreCase = true)) {
                expectedLang
            } else {
                null
            }
            val clearCollectrManual = sealed.sealedId.startsWith("custom_sealed_collectr_") &&
                (sealed.manualPricePln ?: 0.0) > 0.0 &&
                ((sealed.avg7Eur ?: 0.0) > 0.0 || (sealed.trendEur ?: 0.0) > 0.0)
            if (newLang != null || clearCollectrManual) {
                sealedToFix.add(
                    sealed.copy(
                        language = newLang ?: sealed.language,
                        manualPricePln = if (clearCollectrManual) null else sealed.manualPricePln
                    )
                )
            }
        }
        if (sealedToFix.isNotEmpty()) {
            sealedProductDao.upsertSealedProducts(sealedToFix)
        }
    }

    suspend fun importScrapedCollectrItems(
        context: Context,
        scraped: List<com.example.data.remote.CollectrScrapedProduct>
    ): com.example.data.remote.CollectrImportSummary = withContext(Dispatchers.IO) {
        val catalogCards = cardCatalogDao.getAllCardsOnce()
        val catalogSealed = sealedProductDao.getAllSealedOnce()
        val allSets = setDao.getAllSetsOnce()
        val setLangById = allSets.associate { it.setId to it.language.trim().lowercase() }
        val setLangByNormName = HashMap<String, String>(allSets.size * 2)
        for (s in allSets) {
            val lang = s.language.trim().lowercase()
            if (lang.isBlank()) continue
            val norm = com.example.data.remote.CollectrStrictMatcher.normalizeSetName(s.name)
            if (norm.isNotEmpty()) setLangByNormName.putIfAbsent(norm, lang)
            val rawLower = s.name.trim().lowercase()
            if (rawLower.isNotEmpty()) setLangByNormName.putIfAbsent(rawLower, lang)
        }
        val prefs = preferences.getSnapshot()
        val usdPlnRate = prefs.usdPlnRate.takeIf { it in 2.0..8.0 } ?: 4.10
        val decisions = com.example.data.remote.CollectrStrictMatcher.matchAll(
            scraped = scraped,
            catalogCards = catalogCards,
            catalogSealed = catalogSealed
        )

        data class CardKey(val cardId: String, val variant: String, val condition: String)
        data class SealedKey(val sealedId: String, val condition: String)

        val desiredCards = LinkedHashMap<CardKey, Int>()
        val desiredSealed = LinkedHashMap<SealedKey, Int>()
        val customCardsToUpsert = LinkedHashMap<String, CardCatalogEntity>()
        val customSealedToUpsert = LinkedHashMap<String, SealedProductEntity>()
        val customSetsToRegister = LinkedHashMap<String, String>()
        val skipped = ArrayList<com.example.data.remote.CollectrMatchDecision.Skipped>()
        val matchedLines = ArrayList<String>()
        val ignoredLines = ArrayList<String>()

        for (i in decisions.indices) {
            val d = decisions[i]
            val src = scraped.getOrNull(i)
            when (d) {
                is com.example.data.remote.CollectrMatchDecision.MatchedCard -> {
                    val resolvedLang = setLangById[d.card.setId]?.takeIf { it.isNotBlank() } ?: d.card.language
                    val k = CardKey(d.card.cardId, d.variant.name, d.condition.name)
                    desiredCards[k] = (desiredCards[k] ?: 0) + d.quantity
                    matchedLines.add("[KARTA] ${d.card.name} (${d.card.setName} ${d.card.displayNumber}, ${resolvedLang.uppercase()}) -> ${d.variant.labelPl}, ${d.condition.name}, x${d.quantity} (TCG ID: ${src?.productId ?: "-"})")
                }
                is com.example.data.remote.CollectrMatchDecision.MatchedSealed -> {
                    val resolvedLang = setLangById[d.sealed.setId]?.takeIf { it.isNotBlank() } ?: d.sealed.language
                    val k = SealedKey(d.sealed.sealedId, d.condition.name)
                    desiredSealed[k] = (desiredSealed[k] ?: 0) + d.quantity
                    matchedLines.add("[SEALED] ${d.sealed.name} (${d.sealed.setName}, ${resolvedLang.uppercase()}) -> ${d.condition.name}, x${d.quantity} (TCG ID: ${src?.productId ?: "-"})")
                }
                is com.example.data.remote.CollectrMatchDecision.CreateCustomCard -> {
                    val item = d.source
                    val idSuffix = item.productId?.takeIf { it > 0L }?.toString()
                        ?: "${item.productName.lowercase()}|${item.cardNumber.lowercase()}|${d.language}".hashCode().toUInt().toString(16)
                    val customCardId = "custom_collectr_card_$idSuffix"
                    val cleanName = item.productName.trim().ifBlank { "Custom Card #$idSuffix" }
                    val cleanSet = item.groupName.trim().ifBlank { "Custom" }
                    val resolvedLang = setLangByNormName[com.example.data.remote.CollectrStrictMatcher.normalizeSetName(cleanSet)]?.takeIf { it.isNotBlank() }
                        ?: setLangByNormName[cleanSet.lowercase()]?.takeIf { it.isNotBlank() }
                        ?: d.language
                    val cleanNum = item.cardNumber.trim()
                    val cleanRarity = item.rarity.trim().ifBlank { "Custom" }
                    val pricePln = item.marketPriceUsd?.takeIf { it > 0.0 }?.let {
                        kotlin.math.round(it * usdPlnRate * 100.0) / 100.0
                    }
                    val localImg = downloadCollectrCustomImage(context, customCardId, item.imageUrl)
                    val validTcgId = item.productId?.takeIf { it in 1L..9_999_999L }
                    customCardsToUpsert[customCardId] = CardCatalogEntity(
                        cardId = customCardId,
                        setId = "CUSTOM",
                        setName = cleanSet,
                        localId = cleanNum.substringBefore('/').ifBlank { "1" },
                        setCardCount = 0,
                        displayNumber = cleanNum,
                        name = cleanName,
                        rarity = cleanRarity,
                        category = "Pokemon",
                        imageUrl = localImg,
                        hasNormal = d.variant == CardVariant.NORMAL,
                        hasHolo = d.variant == CardVariant.HOLO,
                        hasReverse = d.variant == CardVariant.REVERSE_HOLO,
                        hasFirstEdition = d.variant == CardVariant.FIRST_EDITION,
                        manualPricePln = pricePln,
                        language = resolvedLang,
                        tcgplayerProductId = validTcgId
                    )
                    if (!cleanSet.equals("Custom", ignoreCase = true)) {
                        customSetsToRegister.putIfAbsent(cleanSet, resolvedLang)
                    }
                    val k = CardKey(customCardId, d.variant.name, d.condition.name)
                    desiredCards[k] = (desiredCards[k] ?: 0) + d.quantity
                    matchedLines.add("[CUSTOM KARTA] $cleanName ($cleanSet $cleanNum, ${resolvedLang.uppercase()}) -> ${d.variant.labelPl}, ${d.condition.name}, x${d.quantity} (cena: ${pricePln?.let { "${it} zł" } ?: "brak"})")
                }
                is com.example.data.remote.CollectrMatchDecision.CreateCustomSealed -> {
                    val item = d.source
                    val idSuffix = item.productId?.takeIf { it > 0L }?.toString()
                        ?: "${item.productName.lowercase()}|${item.groupName.lowercase()}|${d.language}".hashCode().toUInt().toString(16)
                    val customSealedId = "custom_sealed_collectr_$idSuffix"
                    val cleanName = item.productName.trim().ifBlank { "Custom Product #$idSuffix" }
                    val cleanSet = item.groupName.trim().ifBlank { "Custom" }
                    val resolvedLang = setLangByNormName[com.example.data.remote.CollectrStrictMatcher.normalizeSetName(cleanSet)]?.takeIf { it.isNotBlank() }
                        ?: setLangByNormName[cleanSet.lowercase()]?.takeIf { it.isNotBlank() }
                        ?: d.language
                    val pricePln = item.marketPriceUsd?.takeIf { it > 0.0 }?.let {
                        kotlin.math.round(it * usdPlnRate * 100.0) / 100.0
                    }
                    val localImg = downloadCollectrCustomImage(context, customSealedId, item.imageUrl)
                    val validTcgId = item.productId?.takeIf { it in 1L..9_999_999L }
                    customSealedToUpsert[customSealedId] = SealedProductEntity(
                        sealedId = customSealedId,
                        setId = "CUSTOM",
                        setName = cleanSet,
                        setCode = "CUSTOM",
                        name = cleanName,
                        imageUrl = localImg,
                        manualPricePln = pricePln,
                        language = resolvedLang,
                        tcgplayerProductId = validTcgId
                    )
                    if (!cleanSet.equals("Custom", ignoreCase = true)) {
                        customSetsToRegister.putIfAbsent(cleanSet, resolvedLang)
                    }
                    val k = SealedKey(customSealedId, d.condition.name)
                    desiredSealed[k] = (desiredSealed[k] ?: 0) + d.quantity
                    matchedLines.add("[CUSTOM SEALED] $cleanName ($cleanSet, ${resolvedLang.uppercase()}) -> ${d.condition.name}, x${d.quantity} (cena: ${pricePln?.let { "${it} zł" } ?: "brak"})")
                }
                is com.example.data.remote.CollectrMatchDecision.Skipped -> skipped.add(d)
                com.example.data.remote.CollectrMatchDecision.IgnoredNotOwned -> {
                    if (src != null) {
                        ignoredLines.add("${src.productName.ifBlank { "Pozycja" }} (owned=${src.isOwned}, watchlist=${src.isWatchlist}, qty=${src.quantity})")
                    }
                }
            }
        }

        if (customCardsToUpsert.isNotEmpty()) {
            cardCatalogDao.upsertCards(customCardsToUpsert.values.toList())
        }
        if (customSealedToUpsert.isNotEmpty()) {
            sealedProductDao.upsertSealedProducts(customSealedToUpsert.values.toList())
        }
        for ((setName, lang) in customSetsToRegister) {
            preferences.addCustomSet(setName, lang)
        }

        val existingCards = collectionDao.getCollectionWithCardsOnce()
        val existingCardQtyByKey = existingCards.groupBy {
            CardKey(it.item.cardId, it.item.variant, it.item.condition)
        }.mapValues { (_, list) -> list.sumOf { it.item.quantity.coerceAtLeast(1) } }

        val existingSealed = sealedCollectionDao?.getSealedCollectionWithProductsOnce().orEmpty()
        val existingSealedQtyByKey = existingSealed.groupBy {
            SealedKey(it.item.sealedId, it.item.condition)
        }.mapValues { (_, list) -> list.sumOf { it.item.quantity.coerceAtLeast(1) } }

        var importedCount = 0
        var alreadyOwnedCount = 0
        val now = System.currentTimeMillis()
        val cardsToInsert = ArrayList<CollectionItemEntity>()
        val sealedToInsert = ArrayList<SealedCollectionItemEntity>()

        for ((key, targetQty) in desiredCards) {
            val curQty = existingCardQtyByKey[key] ?: 0
            if (curQty >= targetQty) {
                alreadyOwnedCount += targetQty
            } else {
                val delta = (targetQty - curQty).coerceAtLeast(1)
                cardsToInsert.add(
                    CollectionItemEntity(
                        cardId = key.cardId,
                        variant = key.variant,
                        condition = key.condition,
                        quantity = delta,
                        purchasePricePln = 0.0,
                        addedAt = now
                    )
                )
                importedCount += delta
                if (curQty > 0) alreadyOwnedCount += curQty
            }
        }

        for ((key, targetQty) in desiredSealed) {
            val curQty = existingSealedQtyByKey[key] ?: 0
            if (curQty >= targetQty) {
                alreadyOwnedCount += targetQty
            } else {
                val delta = (targetQty - curQty).coerceAtLeast(1)
                sealedToInsert.add(
                    SealedCollectionItemEntity(
                        sealedId = key.sealedId,
                        condition = key.condition,
                        quantity = delta,
                        purchasePricePln = 0.0,
                        addedAt = now
                    )
                )
                importedCount += delta
                if (curQty > 0) alreadyOwnedCount += curQty
            }
        }

        if (cardsToInsert.isNotEmpty() || sealedToInsert.isNotEmpty()) {
            val applyInserts: suspend () -> Unit = {
                if (cardsToInsert.isNotEmpty()) {
                    collectionDao.insertItems(cardsToInsert)
                }
                if (sealedToInsert.isNotEmpty()) {
                    for (sItem in sealedToInsert) {
                        sealedCollectionDao?.insertItem(sItem)
                    }
                }
            }
            if (database != null) {
                database.withTransaction { applyInserts() }
            } else {
                applyInserts()
            }
            _emptySpotlightCard.value = null
            val prefs = preferences.getSnapshot()
            syncTcgplayerCatalogPricesInternal(MarketPriceSource.fromRaw(prefs.priceSourceMode))
            recordTodaySnapshot()
            repoScope.launch { syncHistoricalCardmarketPricesForCollection() }
        }

        com.example.data.remote.CollectrImportSummary(
            totalScraped = scraped.sumOf { it.quantity.coerceAtLeast(1) },
            importedCount = importedCount,
            alreadyOwnedCount = alreadyOwnedCount,
            skippedItems = skipped,
            matchedLines = matchedLines,
            ignoredLines = ignoredLines
        )
    }

    private companion object {
        val ALPHA_DIGITS_REGEX = Regex("""^([a-z]+)0*(\d+)$""")
    }
}
