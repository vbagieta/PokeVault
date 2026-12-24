package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.CardCatalogDao
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CardVisualHashDao
import com.example.data.local.CardVisualHashEntity
import com.example.scanner.CardVisualHasher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.data.local.CollectionDao
import com.example.data.local.CollectionItemEntity
import com.example.data.local.CollectionItemWithCard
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
    private val hashIndexMutex = Mutex()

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
            repoScope.launch {
                ensureVisualHashesIndexed()
            }
        }
        return result
    }

    suspend fun importModuleZip(
        context: Context,
        uri: Uri,
        sha256: String = ""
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
            repoScope.launch {
                syncCollectionPricesAndRecordSnapshot(forceAll = true)
            }
            repoScope.launch {
                ensureVisualHashesIndexed()
            }
        }
        return result
    }

    suspend fun ensureVisualHashesIndexed(
        onProgress: ((done: Int, total: Int) -> Unit)? = null
    ): Int = withContext(Dispatchers.IO) {
        val dao = cardVisualHashDao ?: return@withContext 0
        hashIndexMutex.withLock {
            val missing = cardCatalogDao.getCardsMissingVisualHashesOnce()
            if (missing.isEmpty()) return@withLock 0
            val total = missing.size
            var indexed = 0
            val batch = ArrayList<CardVisualHashEntity>(100)
            for (card in missing) {
                val fp = CardVisualHasher.hashLocalImageFile(card.imageUrl)
                if (fp != null) {
                    batch.add(
                        CardVisualHashEntity(
                            cardId = card.cardId,
                            language = card.language,
                            artDHash = fp.artDHash,
                            fullDHash = fp.fullDHash,
                            colorSignature = fp.colorSignature
                        )
                    )
                }
                indexed++
                if (batch.size >= 100) {
                    dao.upsertHashes(batch.toList())
                    batch.clear()
                    onProgress?.invoke(indexed, total)
                }
            }
            if (batch.isNotEmpty()) {
                dao.upsertHashes(batch)
            }
            onProgress?.invoke(total, total)
            indexed
        }
    }

    suspend fun getCardsForScanner(): List<CardCatalogEntity> = withContext(Dispatchers.IO) {
        val prefs = preferences.getSnapshot()
        val langs = prefs.enabledApiLanguages
        val cards = cardCatalogDao.getCardsByLanguagesOnce(langs)
        if (prefs.hideUnmappedSealed) {
            cards.filter { it.cardmarketProductId != null && it.cardmarketProductId > 0L }
        } else {
            cards
        }
    }

    suspend fun getVisualHashesForScanner(): List<CardVisualHashEntity> = withContext(Dispatchers.IO) {
        val dao = cardVisualHashDao ?: return@withContext emptyList()
        val prefs = preferences.getSnapshot()
        dao.getHashesByLanguagesOnce(prefs.enabledApiLanguages)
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
            preferences.prefsFlow.map { it.eurPlnRate to it.priceMetricMode }.distinctUntilChanged()
        ) { cardItems, sealedItems, (eurPlnRate, priceMetricMode) ->
            val priceType = runCatching { CardmarketPriceType.valueOf(priceMetricMode) }
                .getOrDefault(CardmarketPriceType.AVG)
            buildPortfolioSummary(
                items = cardItems.filterNot {
                    !it.card.cardId.startsWith("custom_") && it.card.language.lowercase().startsWith("zh")
                },
                sealedItems = sealedItems.filterNot {
                    !it.sealed.sealedId.startsWith("custom_sealed_") && it.sealed.language.lowercase().startsWith("zh")
                },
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
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream)
            } ?: return@runCatching null

            val maxDim = 1200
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

    suspend fun clearCollection() {
        withContext(Dispatchers.IO) {
            collectionDao.clearCollection()
            sealedCollectionDao?.clearSealedCollection()
            snapshotDao.clearSnapshots()
            _emptySpotlightCard.value = null
            ensureEmptySpotlightCardPicked()
        }
    }

    suspend fun exportBackupToUri(context: Context, uri: Uri): Result<Int> {
        return withContext(Dispatchers.IO) {
            val prefs = preferences.getSnapshot()
            val items = collectionDao.getCollectionWithCardsOnce()
                .filterNot {
                !it.card.cardId.startsWith("custom_") && it.card.language.lowercase().startsWith("zh")
            }
            val sealedItems = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
                .orEmpty()
                .filterNot {
                    !it.sealed.sealedId.startsWith("custom_sealed_") && it.sealed.language.lowercase().startsWith("zh")
                }
            val snapshots = snapshotDao.getAllSnapshotsOnce()
            val payload = BackupPayloadDto(
                schemaVersion = 4,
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
                        imageUrl = null,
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
                        imageUrl = null,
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
                },
                customSets = prefs.customSets.map { cs ->
                    BackupCustomSetDto(name = cs.name, language = cs.language)
                },
                preferences = BackupPreferencesDto(
                    enabledLanguages = prefs.enabledLanguages.map { it.name },
                    eurPlnRate = prefs.eurPlnRate,
                    dailyPriceSnapshotsEnabled = prefs.dailyPriceSnapshotsEnabled,
                    hiddenSetIds = prefs.hiddenSetIds.toList(),
                    customRarityOrder = prefs.customRarityOrder,
                    defaultCollectionSort = prefs.defaultCollectionSort,
                    defaultCollectionSealedSort = prefs.defaultCollectionSealedSort,
                    defaultSetCardsSort = prefs.defaultSetCardsSort,
                    defaultSetSealedSort = prefs.defaultSetSealedSort,
                    hideUnmappedSealed = prefs.hideUnmappedSealed,
                    priceMetricMode = prefs.priceMetricMode
                )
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
            val validItems = parsed.items.filterNot {
                !it.cardId.startsWith("custom_") && it.language.lowercase().startsWith("zh")
            }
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
                    if (backupManualPrice != null && matchedCatalog.manualPricePln != backupManualPrice) {
                        catalogCardsToUpsert[matchedCatalog.cardId] = matchedCatalog.copy(manualPricePln = backupManualPrice)
                    } else if (!catalogCardsToUpsert.containsKey(matchedCatalog.cardId)) {
                        // Already present in catalog with its real imageUrl — skip re-inserting a ghost copy.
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

            val validSealed = parsed.sealedItems.filterNot {
                !it.sealedId.startsWith("custom_sealed_") && it.language.lowercase().startsWith("zh")
            }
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
                    if (backupManualPrice != null && matchedSealed.manualPricePln != backupManualPrice) {
                        sealedCatalogToUpsert[matchedSealed.sealedId] = matchedSealed.copy(manualPricePln = backupManualPrice)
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
                sealedCollectionItems.forEach { item ->
                    sealedCollectionDao.insertItem(item)
                }
            }

            val snapshots = parsed.snapshots.map { it.toEntity() }
            if (snapshots.isNotEmpty()) {
                snapshotDao.upsertSnapshots(snapshots)
            }

            val backupPrefs = parsed.preferences
            val restoredLangs = backupPrefs?.enabledLanguages
                ?.mapNotNull { token -> runCatching { CardLanguage.valueOf(token.trim()) }.getOrNull() }
                ?.toSet()
                ?.takeIf { it.isNotEmpty() }
            val restoredCustomSets = parsed.customSets.mapNotNull { cs ->
                val cleanName = cs.name.trim()
                if (cleanName.isEmpty()) null else CustomSetEntry(cleanName, cs.language)
            }
            if (backupPrefs != null || restoredCustomSets.isNotEmpty()) {
                preferences.restoreFromBackup(
                    enabledLanguages = restoredLangs,
                    eurPlnRate = backupPrefs?.eurPlnRate ?: parsed.eurPlnRate,
                    dailyPriceSnapshotsEnabled = backupPrefs?.dailyPriceSnapshotsEnabled,
                    hiddenSetIds = backupPrefs?.hiddenSetIds?.toSet(),
                    customRarityOrder = backupPrefs?.customRarityOrder,
                    defaultCollectionSort = backupPrefs?.defaultCollectionSort,
                    defaultCollectionSealedSort = backupPrefs?.defaultCollectionSealedSort,
                    defaultSetCardsSort = backupPrefs?.defaultSetCardsSort,
                    defaultSetSealedSort = backupPrefs?.defaultSetSealedSort,
                    hideUnmappedSealed = backupPrefs?.hideUnmappedSealed,
                    priceMetricMode = backupPrefs?.priceMetricMode,
                    customSets = restoredCustomSets,
                    replaceExisting = replaceExisting
                )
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
            .filterNot {
                !it.card.cardId.startsWith("custom_") && it.card.language.lowercase().startsWith("zh")
            }
        val sealedItems = sealedCollectionDao?.getSealedCollectionWithProductsOnce()
            ?.filterNot {
                !it.sealed.sealedId.startsWith("custom_sealed_") && it.sealed.language.lowercase().startsWith("zh")
            }
            .orEmpty()
        if (items.isEmpty() && sealedItems.isEmpty() && snapshotDao.getAllSnapshotsOnce().isEmpty()) {
            return
        }
        val prefs = preferences.getSnapshot()
        val eurPlnRate = overrideRate
            ?: prefs.eurPlnRate.takeIf { it in 2.5..8.0 }
            ?: 4.30
        val priceType = runCatching { CardmarketPriceType.valueOf(prefs.priceMetricMode) }
            .getOrDefault(CardmarketPriceType.AVG)
        val summary = buildPortfolioSummary(items, sealedItems, eurPlnRate, priceType)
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
        priceType: CardmarketPriceType = CardmarketPriceType.AVG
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
