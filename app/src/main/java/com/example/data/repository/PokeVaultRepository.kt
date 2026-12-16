package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.CardCatalogDao
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CardVisualHashDao
import com.example.data.local.CollectionDao
import com.example.data.local.CollectionItemEntity
import com.example.data.local.CollectionItemWithCard
import com.example.data.local.PokeVaultDatabase
import com.example.data.local.PortfolioSnapshotEntity
import com.example.data.local.SealedCollectionDao
import com.example.data.local.SealedCollectionItemEntity
import com.example.data.local.SealedCollectionItemWithProduct
import com.example.data.local.SealedProductDao
import com.example.data.local.SealedProductEntity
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
import com.example.domain.model.FinishBreakdownItem
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.GroupedCollectionSealed
import com.example.domain.model.OcrMatchResolution
import com.example.domain.model.PhysicalSetFilter
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.RarityBreakdownItem
import com.example.domain.model.buildCardSearchQueryParts
import com.example.domain.model.cardLanguage
import com.example.domain.model.cardNumberGroupKey
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.effectiveUnitPricePln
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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

class PokeVaultRepository(
    private val setDao: SetDao,
    private val cardCatalogDao: CardCatalogDao,
    private val sealedProductDao: SealedProductDao,
    private val collectionDao: CollectionDao,
    private val snapshotDao: SnapshotDao,
    private val preferences: VaultPreferences,
    private val zipImporter: DatabaseZipImporter,
    private val backupManager: BackupManager,
    private val cardVisualHashDao: CardVisualHashDao? = null,
    private val sealedCollectionDao: SealedCollectionDao? = null,
    private val priceClient: CardmarketPriceGuideClient? = null,
    private val database: PokeVaultDatabase? = null
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
            runDailySnapshotIfDue()
        }
    }

    suspend fun importDatabaseZip(context: Context, uri: Uri): Result<DatabaseImportStats> {
        val result = zipImporter.importFromUri(context, uri)
        result.onSuccess { stats ->
            cardVisualHashDao?.clearHashes()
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
        uri: Uri
    ): Result<com.example.data.source.ModuleImportStats> {
        val prevMap = preferences.getSnapshot().installedModules
            .associate { it.moduleId to it.setIds }
        val result = zipImporter.importModuleFromUri(context, uri, prevMap)
        result.onSuccess { stats ->
            cardVisualHashDao?.clearHashes()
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
                    importedAtMillis = stats.importedAtMillis
                )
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

    suspend fun ensureEmptySpotlightCardPicked() {
        withContext(Dispatchers.IO) {
            if (_emptySpotlightCard.value != null) return@withContext
            if (collectionDao.getOwnedCardIds().isNotEmpty()) return@withContext
            if (!spotlightPickInFlight.compareAndSet(false, true)) return@withContext
            try {
                if (_emptySpotlightCard.value != null || collectionDao.getOwnedCardIds().isNotEmpty()) {
                    return@withContext
                }
                val prefs = preferences.getSnapshot()
                if (!prefs.databaseImported && prefs.installedModules.isEmpty()) {
                    _emptySpotlightCard.value = null
                    return@withContext
                }
                val enabledLangs = prefs.orderedEnabledLanguages()

                var pool: List<CardCatalogEntity> = emptyList()
                for (lang in enabledLangs) {
                    val sets = lang.apiLanguages.flatMap { apiLang ->
                        setDao.getSetsByApiLanguageOnce(apiLang)
                    }.filter { PhysicalSetFilter.isPhysicalSet(it) && !it.language.lowercase().startsWith("zh") }
                    if (sets.isNotEmpty()) {
                        val pickedSet = sets.random()
                        val cards = cardCatalogDao.getCardsBySetIdOnce(pickedSet.setId)
                            .filterNot { it.language.lowercase().startsWith("zh") }
                        if (cards.isNotEmpty()) {
                            pool = cards
                            break
                        }
                    }
                }
                if (pool.isEmpty()) {
                    val anySet = setDao.getAllSetsOnce().firstOrNull {
                        PhysicalSetFilter.isPhysicalSet(it) && !it.language.lowercase().startsWith("zh")
                    }
                    if (anySet != null) {
                        pool = cardCatalogDao.getCardsBySetIdOnce(anySet.setId)
                            .filterNot { it.language.lowercase().startsWith("zh") }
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

    fun observeSetOwnedCounts(): Flow<List<SetOwnedCountTuple>> = collectionDao.observeSetOwnedCounts()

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
            buildGroupedCards(items.filterNot { it.card.language.lowercase().startsWith("zh") })
        }
    }

    fun observeGroupedSealedCollection(): Flow<List<GroupedCollectionSealed>> {
        val dao = sealedCollectionDao ?: return flowOf(emptyList())
        return dao.observeSealedCollectionWithProducts().map { items ->
            buildGroupedSealed(items.filterNot { it.sealed.language.lowercase().startsWith("zh") })
        }
    }

    fun observePortfolioSummary(): Flow<PortfolioSummary> {
        val sealedFlow = sealedCollectionDao?.observeSealedCollectionWithProducts() ?: flowOf(emptyList())
        return combine(
            collectionDao.observeCollectionWithCards(),
            sealedFlow,
            preferences.prefsFlow.map { it.eurPlnRate to it.priceMetricMode }.distinctUntilChanged()
        ) { cardItems, sealedItems, (eurPlnRate, priceMetricMode) ->
            val priceType = runCatching { CardmarketPriceType.valueOf(priceMetricMode) }
                .getOrDefault(CardmarketPriceType.TREND)
            buildPortfolioSummary(
                items = cardItems.filterNot { it.card.language.lowercase().startsWith("zh") },
                sealedItems = sealedItems.filterNot { it.sealed.language.lowercase().startsWith("zh") },
                eurPlnRate = eurPlnRate,
                priceType = priceType
            )
        }
    }

    fun observeChartPoints(): Flow<List<ChartPoint>> {
        return snapshotDao.observeAllSnapshots().map { list ->
            list.map { snap ->
                ChartPoint(
                    dateKey = snap.dateKey,
                    displayDate = snap.dateKey,
                    totalCardsCount = snap.totalCardsCount,
                    totalValuePln = snap.totalValuePln,
                    totalValueEur = snap.totalValueEur,
                    totalCostPln = snap.totalCostPln
                )
            }
        }
    }

    suspend fun setDailyPriceSnapshotsEnabled(enabled: Boolean) {
        preferences.setDailyPriceSnapshotsEnabled(enabled)
        if (enabled) {
            repoScope.launch { runDailySnapshotIfDue() }
        }
    }

    suspend fun setManualCardPricePln(cardId: String, manualPricePln: Double?) {
        withContext(Dispatchers.IO) {
            val sanitized = manualPricePln?.takeIf { it > 0.0 }
            cardCatalogDao.updateManualPricePln(cardId, sanitized)
            recordTodaySnapshot()
        }
    }

    suspend fun setManualSealedPricePln(sealedId: String, manualPricePln: Double?) {
        withContext(Dispatchers.IO) {
            val sanitized = manualPricePln?.takeIf { it > 0.0 }
            sealedProductDao.updateManualPricePln(sealedId, sanitized)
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
        forceAll: Boolean = false
    ): Result<PriceSyncStats> = withContext(Dispatchers.IO) {
        runCatching {
            val client = priceClient
                ?: throw IllegalStateException("Klient Cardmarket nie jest dostępny.")
            val prefs = preferences.getSnapshot()
            val liveRate = client.fetchEurPlnRate() ?: prefs.eurPlnRate.takeIf { it in 2.5..8.0 } ?: 4.30

            val cardProductIds = cardCatalogDao.getAllCardmarketProductIdsOnce().toSet()
            val sealedProductIds = sealedProductDao.getAllSealedProductIdsOnce().toSet()
            val allProductIds = cardProductIds + sealedProductIds

            val now = System.currentTimeMillis()
            val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

            if (allProductIds.isEmpty()) {
                preferences.updatePriceSyncMeta(
                    eurPlnRate = liveRate,
                    syncedAtMillis = now,
                    snapshotDateKey = todayKey
                )
                recordTodaySnapshot(overrideRate = liveRate)
                return@runCatching PriceSyncStats(
                    checkedCount = 0,
                    pricedCount = 0,
                    eurPlnRate = liveRate
                )
            }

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
                }
                if (database != null) {
                    database.withTransaction { applyUpdates() }
                } else {
                    applyUpdates()
                }
            }

            preferences.updatePriceSyncMeta(
                eurPlnRate = liveRate,
                syncedAtMillis = now,
                snapshotDateKey = todayKey,
                priceGuideTag = guideResult.remoteVersionTag
            )
            recordTodaySnapshot(overrideRate = liveRate)

            PriceSyncStats(
                checkedCount = allProductIds.size,
                pricedCount = pricedCount,
                eurPlnRate = liveRate
            )
        }
    }

    suspend fun checkAndSyncCardmarketPricesIfDue() {
        runCatching {
            val prefs = preferences.getSnapshot()
            if (!prefs.databaseImported) return
            healOwnedCardsMetadataFromCatalog()
            val now = System.currentTimeMillis()
            val minIntervalMs = 6L * 60L * 60L * 1000L
            if (prefs.lastPriceSyncAtMillis > 0L && (now - prefs.lastPriceSyncAtMillis) < minIntervalMs) {
                return
            }
            syncCollectionPricesAndRecordSnapshot(forceAll = false)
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

    suspend fun setPriceMetricMode(modeName: String) {
        preferences.setPriceMetricMode(modeName)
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

    suspend fun clearCollection() {
        withContext(Dispatchers.IO) {
            collectionDao.clearCollection()
            sealedCollectionDao?.clearSealedCollection()
            snapshotDao.clearSnapshots()
            _emptySpotlightCard.value = null
            ensureEmptySpotlightCardPicked()
        }
    }

    suspend fun deleteLocalDatabase(context: Context) {
        withContext(Dispatchers.IO) {
            setDao.clearSets()
            cardCatalogDao.clearCatalog()
            sealedProductDao?.clearSealedProducts()
            cardVisualHashDao?.clearHashes()
            zipImporter.clearImportedMedia(context)
            _emptySpotlightCard.value = null
            preferences.clearDatabaseImported()
        }
    }

    suspend fun exportBackupToUri(context: Context, uri: Uri): Result<Int> {
        return withContext(Dispatchers.IO) {
            val prefs = preferences.getSnapshot()
            val items = collectionDao.getCollectionWithCardsOnce()
                .filterNot { it.card.language.lowercase().startsWith("zh") }
            val sealedItems = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
                .orEmpty()
                .filterNot { it.sealed.language.lowercase().startsWith("zh") }
            val snapshots = snapshotDao.getAllSnapshotsOnce()
            val payload = BackupPayloadDto(
                schemaVersion = 3,
                exportedAt = System.currentTimeMillis(),
                eurPlnRate = prefs.eurPlnRate,
                items = items.map { pair ->
                    BackupCollectionItemDto(
                        cardId = pair.card.cardId,
                        setId = pair.card.setId,
                        setName = pair.card.setName,
                        localId = pair.card.localId,
                        setCardCount = pair.card.setCardCount,
                        displayNumber = pair.card.displayNumber,
                        name = pair.card.name,
                        rarity = pair.card.rarity,
                        category = pair.card.category,
                        imageUrl = pair.card.imageUrl,
                        hasNormal = pair.card.hasNormal,
                        hasHolo = pair.card.hasHolo,
                        hasReverse = pair.card.hasReverse,
                        hasFirstEdition = pair.card.hasFirstEdition,
                        trendEur = pair.card.trendEur,
                        trendHoloEur = pair.card.trendHoloEur,
                        avg7Eur = pair.card.avg7Eur,
                        lowEur = pair.card.lowEur,
                        lowHoloEur = pair.card.lowHoloEur,
                        manualPricePln = pair.card.manualPricePln,
                        cardmarketProductId = pair.card.cardmarketProductId,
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
                        setName = pair.sealed.setName,
                        setCode = pair.sealed.setCode,
                        name = pair.sealed.name,
                        imageUrl = pair.sealed.imageUrl,
                        trendEur = pair.sealed.trendEur,
                        avg7Eur = pair.sealed.avg7Eur,
                        lowEur = pair.sealed.lowEur,
                        manualPricePln = pair.sealed.manualPricePln,
                        cardmarketProductId = pair.sealed.cardmarketProductId,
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
                        recordedAt = s.recordedAt
                    )
                }
            )
            val json = backupManager.serialize(payload)
            backupManager.writeToUri(context, uri, json).map { items.size + sealedItems.size }
        }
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
            val validItems = parsed.items.filterNot { it.language.lowercase().startsWith("zh") }
            val catalogCards = validItems.map { it.toCatalogEntity() }.distinctBy { it.cardId }
            if (catalogCards.isNotEmpty()) {
                cardCatalogDao.upsertCards(catalogCards)
            }
            val collectionItems = validItems.map { it.toCollectionEntity() }
            if (collectionItems.isNotEmpty()) {
                collectionDao.insertItems(collectionItems)
            }

            val validSealed = parsed.sealedItems.filterNot { it.language.lowercase().startsWith("zh") }
            val sealedCatalog = validSealed.map { it.toSealedProductEntity() }.distinctBy { it.sealedId }
            if (sealedCatalog.isNotEmpty()) {
                sealedProductDao.upsertSealedProducts(sealedCatalog)
            }
            val sealedCollectionItems = validSealed.map { it.toSealedCollectionEntity() }
            if (sealedCollectionItems.isNotEmpty() && sealedCollectionDao != null) {
                sealedCollectionItems.forEach { item ->
                    sealedCollectionDao.insertItem(item)
                }
            }

            val snapshots = parsed.snapshots.map { it.toEntity() }
            if (snapshots.isNotEmpty()) {
                snapshotDao.upsertSnapshots(snapshots)
            }
            healOwnedCardsMetadataFromCatalog()
            recordTodaySnapshot()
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

    suspend fun recordTodaySnapshot(overrideRate: Double? = null) {
        val items = collectionDao.getCollectionWithCardsOnce()
            .filterNot { it.card.language.lowercase().startsWith("zh") }
        val sealedItems = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
            ?.filterNot { it.sealed.language.lowercase().startsWith("zh") }
            .orEmpty()
        if (items.isEmpty() && sealedItems.isEmpty() && snapshotDao.getAllSnapshotsOnce().isEmpty()) {
            return
        }
        val eurPlnRate = overrideRate
            ?: preferences.getSnapshot().eurPlnRate.takeIf { it in 2.5..8.0 }
            ?: 4.30
        val summary = buildPortfolioSummary(items, sealedItems, eurPlnRate)
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        snapshotDao.upsertSnapshot(
            PortfolioSnapshotEntity(
                dateKey = todayKey,
                totalValuePln = summary.totalValuePln,
                totalValueEur = summary.totalValueEur,
                totalCostPln = summary.totalCostPln,
                eurPlnRate = eurPlnRate,
                totalCardsCount = summary.totalCopies + summary.sealedCopies,
                recordedAt = System.currentTimeMillis()
            )
        )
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
        priceType: CardmarketPriceType = CardmarketPriceType.TREND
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
                priceType = priceType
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
            val unitPln = row.sealed.effectiveUnitPricePln(eurPlnRate, priceType)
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

    private companion object {
        val ALPHA_DIGITS_REGEX = Regex("""^([a-z]+)0*(\d+)$""")
    }
}
