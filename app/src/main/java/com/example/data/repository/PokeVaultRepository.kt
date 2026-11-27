package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.CardCatalogDao
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionDao
import com.example.data.local.CollectionItemEntity
import com.example.data.local.CollectionItemWithCard
import com.example.data.local.PortfolioSnapshotEntity
import com.example.data.local.SetDao
import com.example.data.local.SetEntity
import com.example.data.local.SetOwnedCountTuple
import com.example.data.local.SnapshotDao
import com.example.data.local.VaultPreferences
import com.example.data.local.VaultPrefsSnapshot
import com.example.data.remote.NbpApi
import com.example.data.remote.TcgdexApi
import com.example.data.remote.TcgdexCardDetailDto
import com.example.data.remote.TcgdexSetBriefDto
import com.example.data.remote.TcgdexSetDetailDto
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.CardmarketPriceType
import com.example.domain.model.ChartPoint
import com.example.domain.model.CollectionEntryDetail
import com.example.domain.model.DisplayCurrency
import com.example.domain.model.FinishBreakdownItem
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.PhysicalSetFilter
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.RarityBreakdownItem
import com.example.domain.model.SyncStatus
import com.example.domain.model.OcrMatchResolution
import com.example.domain.model.buildCardSearchQueryParts
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.inferApiLanguageFromScopedId
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.priceEurForVariant
import com.example.domain.model.rarityDisplayPriority
import com.example.domain.model.scopedCardId
import com.example.domain.model.scopedSetId
import com.example.scanner.CardOcrParser
import com.example.scanner.OcrCandidateScorer
import com.example.scanner.OcrTitleScript
import com.example.scanner.ParsedOcrFrame
import com.example.ui.util.CardSortUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class PokeVaultRepository(
    private val setDao: SetDao,
    private val cardCatalogDao: CardCatalogDao,
    private val collectionDao: CollectionDao,
    private val snapshotDao: SnapshotDao,
    private val preferences: VaultPreferences,
    private val tcgdexApi: TcgdexApi,
    private val nbpApi: NbpApi,
    private val backupManager: BackupManager
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val priceRefreshQueue = Channel<String>(Channel.UNLIMITED)
    private val queuedPriceRefreshIds = ConcurrentHashMap.newKeySet<String>()
    private val recentPriceEnqueueMillis = ConcurrentHashMap<String, Long>()
    private val syncedHeaderLanguages = ConcurrentHashMap.newKeySet<String>()
    private val sessionDetailCheckedCardIds = ConcurrentHashMap.newKeySet<String>()

    private val _syncStatus = MutableStateFlow(SyncStatus())
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _emptySpotlightCard = MutableStateFlow<CardCatalogEntity?>(null)
    val emptySpotlightCard: StateFlow<CardCatalogEntity?> = _emptySpotlightCard.asStateFlow()
    private val spotlightPickInFlight = AtomicBoolean(false)

    val prefsFlow: Flow<VaultPrefsSnapshot> = preferences.prefsFlow

    init {
        repoScope.launch {
            ensureInitialCatalogSeeded()
            ensureEmptySpotlightCardPicked()
            ensureTodaySnapshotIfHasCards()
            syncInitialEnabledSetHeadersIfNeeded()
        }
        repoScope.launch {
            for (cardId in priceRefreshQueue) {
                try {
                    refreshSingleCardPriceInternal(cardId)
                } finally {
                    queuedPriceRefreshIds.remove(cardId)
                }
                delay(180L)
            }
        }
    }

    fun enqueuePriceRefresh(cardId: String, force: Boolean = false) {
        val now = System.currentTimeMillis()
        val lastEnqueued = recentPriceEnqueueMillis[cardId] ?: 0L
        if (!force && now - lastEnqueued < 15_000L) {
            return
        }
        if (queuedPriceRefreshIds.add(cardId)) {
            recentPriceEnqueueMillis[cardId] = now
            if (priceRefreshQueue.trySend(cardId).isFailure) {
                queuedPriceRefreshIds.remove(cardId)
            }
        }
    }

    suspend fun ensureInitialCatalogSeeded() {
        withContext(Dispatchers.IO) {
            purgeDigitalOnlySetsFromCache()
            if (setDao.getSetCount() == 0) {
                setDao.upsertSets(SeedCatalog.initialSets)
            }
            if (cardCatalogDao.getCatalogCount() == 0) {
                cardCatalogDao.upsertCards(SeedCatalog.initialCards)
            }
        }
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
                val enabledLangs = prefs.orderedEnabledLanguages()
                val primaryLang = enabledLangs.first()

                var pool: List<CardCatalogEntity> = if (CardLanguage.ENGLISH in enabledLangs) {
                    var enPool = cardCatalogDao.getCardsBySetIdOnce("30th")
                    if (enPool.size < 20) {
                        syncSetCardsById("30th")
                        enPool = cardCatalogDao.getCardsBySetIdOnce("30th")
                    }
                    enPool
                } else {
                    val primaryApiLang = primaryLang.apiLanguages.first()
                    var cachedSets = setDao.getSetsByApiLanguageOnce(primaryApiLang)
                        .filter { PhysicalSetFilter.isPhysicalSet(it) }
                    if (cachedSets.isEmpty()) {
                        runCatching { syncSetHeadersForApiLanguage(primaryApiLang) }
                        cachedSets = setDao.getSetsByApiLanguageOnce(primaryApiLang)
                            .filter { PhysicalSetFilter.isPhysicalSet(it) }
                    }
                    val candidateSet = cachedSets.lastOrNull()
                    if (candidateSet != null) {
                        var setPool = cardCatalogDao.getCardsBySetIdOnce(candidateSet.setId)
                        if (setPool.isEmpty()) {
                            syncSetCardsById(candidateSet.setId)
                            setPool = cardCatalogDao.getCardsBySetIdOnce(candidateSet.setId)
                        }
                        setPool
                    } else {
                        emptyList()
                    }
                }

                val chosen = if (pool.isNotEmpty()) {
                    var fallbackCandidate: CardCatalogEntity? = null
                    var pricedCandidate: CardCatalogEntity? = null
                    for (candidate in pool.shuffled().take(3)) {
                        val detailed = fetchCardDetailAndCache(candidate.cardId) ?: candidate
                        if (fallbackCandidate == null) {
                            fallbackCandidate = detailed
                        }
                        if ((detailed.trendEur ?: 0.0) > 0.0 || (detailed.trendHoloEur ?: 0.0) > 0.0) {
                            pricedCandidate = detailed
                            break
                        }
                    }
                    pricedCandidate ?: fallbackCandidate ?: SeedCatalog.thirtyAnniversaryCards.random()
                } else {
                    SeedCatalog.thirtyAnniversaryCards.random()
                }
                _emptySpotlightCard.value = chosen
            } finally {
                spotlightPickInFlight.set(false)
            }
        }
    }

    private suspend fun purgeDigitalOnlySetsFromCache() {
        val setIdsFromSets = setDao.getAllSetsOnce()
            .filterNot { PhysicalSetFilter.isPhysicalSet(it) }
            .map { it.setId }
        val setIdsFromCards = cardCatalogDao.getDistinctSetIds()
            .filterNot { PhysicalSetFilter.isPhysicalSet(setId = it.substringAfter(":")) }
        val digitalSetIds = (setIdsFromSets + setIdsFromCards).distinct()
        if (digitalSetIds.isNotEmpty()) {
            digitalSetIds.chunked(500).forEach { chunk ->
                setDao.deleteSetsByIds(chunk)
                cardCatalogDao.deleteUnownedCardsBySetIds(chunk)
            }
        }
    }

    private suspend fun syncInitialEnabledSetHeadersIfNeeded() {
        withContext(Dispatchers.IO) {
            purgeDigitalOnlySetsFromCache()
            val enabledLangs = preferences.getSnapshot().orderedEnabledLanguages()
            if (CardLanguage.ENGLISH in enabledLangs) {
                val enCount = setDao.countSetsByApiLanguage("en")
                val withSymbol = setDao.countSetsWithSymbol()
                if (enCount <= SeedCatalog.initialSets.size || withSymbol <= SeedCatalog.initialSets.size) {
                    runCatching { syncSetHeadersForApiLanguage("en") }
                }
            }
            val primary = enabledLangs.first()
            if (primary != CardLanguage.ENGLISH) {
                for (apiLang in primary.apiLanguages) {
                    if (setDao.countSetsByApiLanguage(apiLang) == 0) {
                        runCatching { syncSetHeadersForApiLanguage(apiLang) }
                    }
                }
            }
        }
    }

    suspend fun syncSetsForLanguageIfNeeded(
        language: CardLanguage,
        force: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        val enabledLangs = preferences.getSnapshot().orderedEnabledLanguages()
        if (language !in enabledLangs) {
            return@withContext Result.success(0)
        }
        purgeDigitalOnlySetsFromCache()
        var totalSynced = 0
        var lastError: Throwable? = null
        var anySuccess = false

        coroutineScope {
            val jobs = language.apiLanguages.map { apiLang ->
                async {
                    val cachedCount = setDao.countSetsByApiLanguage(apiLang)
                    val needsSync = force ||
                        !syncedHeaderLanguages.contains(apiLang) ||
                        cachedCount == 0 ||
                        (apiLang == "en" && cachedCount <= SeedCatalog.initialSets.size)
                    if (!needsSync) {
                        anySuccess = true
                        cachedCount
                    } else {
                        runCatching {
                            val synced = syncSetHeadersForApiLanguage(apiLang)
                            syncedHeaderLanguages.add(apiLang)
                            anySuccess = true
                            synced.size
                        }.getOrElse { err ->
                            lastError = err
                            if (cachedCount > 0) {
                                anySuccess = true
                            }
                            cachedCount
                        }
                    }
                }
            }
            totalSynced = jobs.awaitAll().sum()
        }

        if (anySuccess) {
            Result.success(totalSynced)
        } else {
            Result.failure(lastError ?: IllegalStateException("Nie udało się pobrać setów (${language.labelPl})."))
        }
    }

    private suspend fun syncSetHeadersForApiLanguage(apiLang: String): List<SetEntity> {
        val allCachedInLang = setDao.getSetsByApiLanguageOnce(apiLang)
        val staleDigitalIds = allCachedInLang
            .filterNot { PhysicalSetFilter.isPhysicalSet(it) }
            .map { it.setId }
        if (staleDigitalIds.isNotEmpty()) {
            staleDigitalIds.chunked(500).forEach { chunk ->
                setDao.deleteSetsByIds(chunk)
                cardCatalogDao.deleteUnownedCardsBySetIds(chunk)
            }
        }

        val existingById = allCachedInLang
            .filter { PhysicalSetFilter.isPhysicalSet(it) }
            .associateBy { it.setId }
        val remoteSets = tcgdexApi.getSets(apiLang)
        val physicalRemoteSets = remoteSets.filter { it.isPhysicalSet() }
        val sets = physicalRemoteSets.mapIndexed { index, dto ->
            val scopedId = scopedSetId(apiLang, dto.id)
            val existing = existingById[scopedId]
            SetEntity(
                setId = scopedId,
                name = dto.name,
                logoUrl = dto.logo ?: existing?.logoUrl,
                symbolUrl = dto.symbol ?: existing?.symbolUrl,
                officialCount = dto.cardCount?.official ?: existing?.officialCount ?: 0,
                totalCount = dto.cardCount?.total ?: existing?.totalCount ?: 0,
                releaseDate = "s-%04d".format(index),
                cardsSynced = existing?.cardsSynced ?: false,
                updatedAt = System.currentTimeMillis(),
                language = apiLang,
                apiSetId = dto.id
            )
        }
        if (sets.isNotEmpty()) {
            setDao.upsertSets(sets)
        }
        syncedHeaderLanguages.add(apiLang)
        return sets
    }

    fun observeSets(): Flow<List<SetEntity>> = setDao.observeAllSets().map { sets ->
        sets.filter { PhysicalSetFilter.isPhysicalSet(it) }
    }

    fun observeSetOwnedCounts(): Flow<List<SetOwnedCountTuple>> = collectionDao.observeSetOwnedCounts()

    fun observeCardsInSet(setId: String): Flow<List<CardCatalogEntity>> = cardCatalogDao.observeCardsBySetId(setId)

    fun searchLocalCatalog(
        query: String,
        setId: String? = null,
        language: CardLanguage = CardLanguage.ENGLISH
    ): Flow<List<CardCatalogEntity>> {
        val parts = buildCardSearchQueryParts(query)
        return cardCatalogDao.searchCards(
            query = parts.query,
            setId = setId,
            languages = language.apiLanguages,
            altQuery = parts.altQuery,
            localOnly = parts.localOnly,
            altLocalOnly = parts.altLocalOnly
        )
    }

    fun observeGroupedCollection(): Flow<List<GroupedCollectionCard>> {
        return combine(
            collectionDao.observeCollectionWithCards(),
            preferences.prefsFlow
        ) { items, prefs ->
            buildGroupedCards(items, prefs.eurPlnRate, prefs.cardmarketPriceType)
        }
    }

    fun observePortfolioSummary(): Flow<PortfolioSummary> {
        return combine(
            collectionDao.observeCollectionWithCards(),
            preferences.prefsFlow
        ) { items, prefs ->
            buildPortfolioSummary(items, prefs)
        }
    }

    fun observeChartPoints(): Flow<List<ChartPoint>> {
        return snapshotDao.observeAllSnapshots().map { list ->
            list.map { snap ->
                val plPln = snap.totalValuePln - snap.totalCostPln
                val plPct = if (snap.totalCostPln > 0.0) {
                    (plPln / snap.totalCostPln) * 100.0
                } else if (snap.totalValuePln > 0.0) {
                    100.0
                } else {
                    0.0
                }
                ChartPoint(
                    dateKey = snap.dateKey,
                    displayDate = snap.dateKey,
                    totalValuePln = snap.totalValuePln,
                    totalValueEur = snap.totalValueEur,
                    totalCostPln = snap.totalCostPln,
                    profitLossPln = plPln,
                    profitLossPercent = plPct,
                    totalCardsCount = snap.totalCardsCount,
                    eurPlnRate = snap.eurPlnRate
                )
            }
        }
    }

    suspend fun setPreferredCurrency(currency: DisplayCurrency) {
        preferences.setPreferredCurrency(currency)
    }

    suspend fun setScannerAutoAdd(enabled: Boolean) {
        preferences.setScannerAutoAdd(enabled)
    }

    suspend fun setCardmarketPriceType(priceType: CardmarketPriceType) {
        withContext(Dispatchers.IO) {
            preferences.setCardmarketPriceType(priceType)
            recordTodaySnapshot()
        }
    }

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
        purchasePricePln: Double,
        queuePriceFetch: Boolean = true
    ): Long {
        val insertedId = withContext(Dispatchers.IO) {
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
        if (queuePriceFetch) {
            enqueuePriceRefresh(card.cardId)
        }
        return insertedId
    }

    suspend fun updateCollectionEntry(
        entryId: Long,
        variant: CardVariant,
        condition: CardCondition,
        quantity: Int,
        purchasePricePln: Double
    ) {
        withContext(Dispatchers.IO) {
            val existing = collectionDao.getItemById(entryId) ?: return@withContext
            collectionDao.updateItem(
                existing.copy(
                    variant = variant.name,
                    condition = condition.name,
                    quantity = quantity.coerceAtLeast(1),
                    purchasePricePln = purchasePricePln.coerceAtLeast(0.0)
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

    suspend fun clearCollection() {
        withContext(Dispatchers.IO) {
            collectionDao.clearCollection()
            snapshotDao.clearSnapshots()
            _emptySpotlightCard.value = null
            ensureEmptySpotlightCardPicked()
        }
    }

    suspend fun searchRemoteEnglishCards(query: String): Result<List<CardCatalogEntity>> =
        searchRemoteCards(query, CardLanguage.ENGLISH)

    suspend fun searchRemoteCards(
        query: String,
        language: CardLanguage = CardLanguage.ENGLISH
    ): Result<List<CardCatalogEntity>> {
        val clean = query.trim()
        val isSingleDigit = clean.length == 1 && clean[0].isDigit()
        if (clean.length < 2 && !isSingleDigit) return Result.success(emptyList())
        return withContext(Dispatchers.IO) {
            val enabledLangs = preferences.getSnapshot().orderedEnabledLanguages()
            if (language !in enabledLangs) {
                return@withContext Result.success(emptyList())
            }
            runCatching {
                val numberMatch = Regex("""^([A-Za-z0-9-]+)/([A-Za-z0-9-]+)$""").find(clean)
                val denomCount = numberMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                val looksLikeCode = !clean.contains(" ") && clean.any { it.isDigit() } && clean.length <= 12

                val perLangBriefs = coroutineScope {
                    language.apiLanguages.map { apiLang ->
                        async {
                            val briefs = runCatching {
                                if (numberMatch != null) {
                                    val rawNum = numberMatch.groupValues[1]
                                    val stripped = rawNum.trimStart('0').ifEmpty { "0" }
                                    val padded = if (rawNum.all { it.isDigit() } && rawNum.length < 3) rawNum.padStart(3, '0') else rawNum
                                    val variants = listOf(rawNum, rawNum.uppercase(), stripped, padded).distinct()
                                    variants.flatMap { q ->
                                        runCatching { tcgdexApi.searchCardsByLocalId(apiLang, q) }.getOrDefault(emptyList())
                                    }.distinctBy { it.id }
                                } else if (looksLikeCode) {
                                    val stripped = clean.trimStart('0').ifEmpty { clean }
                                    val padded = if (clean.all { it.isDigit() } && clean.length < 3) clean.padStart(3, '0') else clean
                                    val variants = listOf(clean, clean.uppercase(), stripped, padded).distinct()
                                    val byLocalId = variants.flatMap { q ->
                                        runCatching { tcgdexApi.searchCardsByLocalId(apiLang, q) }.getOrDefault(emptyList())
                                    }
                                    val byName = if (clean.any { it.isLetter() } && byLocalId.isEmpty()) {
                                        runCatching { tcgdexApi.searchCardsByName(apiLang, clean) }.getOrDefault(emptyList())
                                    } else {
                                        emptyList()
                                    }
                                    (byLocalId + byName).distinctBy { it.id }
                                } else {
                                    tcgdexApi.searchCardsByName(apiLang, clean)
                                }
                            }.getOrDefault(emptyList())

                            val officialCountByApiSetId = if (denomCount != null && denomCount > 0) {
                                setDao.getSetsByApiLanguageOnce(apiLang)
                                    .associate { it.effectiveApiSetId().lowercase() to it.officialCount }
                            } else {
                                emptyMap()
                            }

                            val physicalBriefs = briefs.filter { brief ->
                                val derivedSetId = brief.id.removeSuffix("-${brief.localId}").ifBlank {
                                    brief.id.substringBefore("-", apiLang)
                                }
                                PhysicalSetFilter.isPhysicalSet(
                                    setId = derivedSetId,
                                    logoUrl = brief.image
                                )
                            }

                            val prioritizedBriefs = if (denomCount != null && denomCount > 0 && officialCountByApiSetId.isNotEmpty()) {
                                physicalBriefs.sortedByDescending { brief ->
                                    val derivedSetId = brief.id.removeSuffix("-${brief.localId}").ifBlank {
                                        brief.id.substringBefore("-", apiLang)
                                    }.lowercase()
                                    if (officialCountByApiSetId[derivedSetId] == denomCount) 1 else 0
                                }
                            } else {
                                physicalBriefs
                            }

                            prioritizedBriefs.map { brief -> apiLang to brief }
                        }
                    }.awaitAll()
                }

                // Interleave across sub-variants (e.g. zh-tw and zh-cn) so both appear within top 30
                val interleaved = mutableListOf<Pair<String, com.example.data.remote.TcgdexCardBriefDto>>()
                val maxPerBucket = perLangBriefs.maxOfOrNull { it.size } ?: 0
                for (i in 0 until maxPerBucket) {
                    for (bucket in perLangBriefs) {
                        if (i < bucket.size) {
                            interleaved.add(bucket[i])
                        }
                    }
                    if (interleaved.size >= 30) break
                }

                val detailedCards = coroutineScope {
                    interleaved.take(30).map { (apiLang, brief) ->
                        async {
                            val scopedId = scopedCardId(apiLang, brief.id)
                            val existing = cardCatalogDao.getCardById(scopedId)
                            runCatching {
                                val detail = tcgdexApi.getCardDetail(apiLang, brief.id)
                                if (detail.isPhysicalSetCard()) {
                                    detail.toEntity(apiLang = apiLang, existingFallback = existing)
                                } else {
                                    null
                                }
                            }.getOrElse {
                                val fallbackApiSetId = brief.id.removeSuffix("-${brief.localId}").ifBlank {
                                    brief.id.substringBefore("-", apiLang)
                                }
                                val scopedSet = scopedSetId(apiLang, fallbackApiSetId)
                                existing ?: CardCatalogEntity(
                                    cardId = scopedId,
                                    setId = scopedSet,
                                    setName = if (isPromoSetIdOrName(fallbackApiSetId, "")) "Black Star Promos" else fallbackApiSetId.uppercase(),
                                    localId = brief.localId,
                                    setCardCount = 0,
                                    displayNumber = brief.localId,
                                    name = brief.name,
                                    rarity = if (isPromoSetIdOrName(fallbackApiSetId, "")) "Black Star Promos" else "Unknown",
                                    imageUrl = brief.image,
                                    hasNormal = true,
                                    language = apiLang,
                                    apiCardId = brief.id
                                )
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                if (detailedCards.isNotEmpty()) {
                    cardCatalogDao.upsertCards(detailedCards)
                }
                detailedCards
            }
        }
    }

    suspend fun syncEnglishSetsCatalog(maxSetsToPreload: Int = 6): Result<Int> =
        syncCatalogs(
            languages = preferences.getSnapshot().enabledLanguages,
            maxSetsPerLanguage = maxSetsToPreload
        )

    suspend fun syncCatalogs(
        languages: Set<CardLanguage>,
        maxSetsPerLanguage: Int = 6
    ): Result<Int> {
        val enabled = preferences.getSnapshot().orderedEnabledLanguages().toSet()
        val targetLanguages = languages.intersect(enabled).ifEmpty { enabled }
        val langLabels = CardLanguage.entries
            .filter { targetLanguages.contains(it) }
            .joinToString(", ") { it.shortBadge }

        return withContext(Dispatchers.IO) {
            _syncStatus.value = _syncStatus.value.copy(
                isSyncing = true,
                message = "Ładowanie katalogów ($langLabels)…",
                isOfflineOrError = false
            )
            runCatching {
                var totalSets = 0
                var importedCards = 0
                val preferredPromoIds = listOf("swshp", "svp", "mep", "smp", "xyp", "bwp", "sv-p", "s-p", "sm-p")

                for (language in CardLanguage.entries.filter { targetLanguages.contains(it) }) {
                    for (apiLang in language.apiLanguages) {
                        val langSets = syncSetHeadersForApiLanguage(apiLang)
                        totalSets += langSets.size
                        val promoMatches = langSets.filter { set ->
                            preferredPromoIds.contains(set.effectiveApiSetId().lowercase())
                        }
                        val recentSets = langSets.takeLast(maxSetsPerLanguage)
                        val targetSetIds = (promoMatches + recentSets)
                            .map { it.setId }
                            .distinct()

                        for (setId in targetSetIds) {
                            runCatching {
                                syncSetCardsById(setId).onSuccess { count ->
                                    importedCards += count
                                }
                            }
                        }
                        recentSets.lastOrNull()?.let { newestSet ->
                            runCatching {
                                hydrateSetCardDetails(newestSet.setId, force = false)
                            }
                        }
                    }
                }

                val now = System.currentTimeMillis()
                preferences.updateLastCatalogSync(now)
                _syncStatus.value = SyncStatus(
                    isSyncing = false,
                    message = "Załadowano katalogi ($langLabels): $totalSets setów, $importedCards kart.",
                    isOfflineOrError = false,
                    lastUpdatedMillis = now
                )
                importedCards
            }.onFailure { err ->
                _syncStatus.value = _syncStatus.value.copy(
                    isSyncing = false,
                    isOfflineOrError = true,
                    message = "Brak sieci lub błąd TCGdex (${err.localizedMessage ?: "offline"}) — używam zapisanego katalogu."
                )
            }
        }
    }

    suspend fun syncSetCardsById(setId: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cachedSet = setDao.getSetById(setId)
            val apiLang = cachedSet?.language ?: inferApiLanguageFromScopedId(setId)
            val apiSetId = cachedSet?.effectiveApiSetId() ?: setId.substringAfter(":")
            if (!PhysicalSetFilter.isPhysicalSet(setId = apiSetId)) {
                return@runCatching 0
            }
            val setDetail = tcgdexApi.getSetDetail(apiLang, apiSetId)
            if (!setDetail.isPhysicalSet()) {
                setDao.deleteSetsByIds(listOf(setId))
                cardCatalogDao.deleteUnownedCardsBySetIds(listOf(setId))
                return@runCatching 0
            }
            val targetScopedSetId = cachedSet?.setId ?: scopedSetId(apiLang, setDetail.id)
            val official = setDetail.cardCount?.official ?: setDetail.cards.size
            val scopedCardIds = setDetail.cards.map { scopedCardId(apiLang, it.id) }
            val existingById = cardCatalogDao.getCardsByIds(scopedCardIds).associateBy { it.cardId }
            val promoSet = isPromoSetIdOrName(setDetail.id, setDetail.name)
            val mapped = setDetail.cards.map { brief ->
                val scopedId = scopedCardId(apiLang, brief.id)
                val existing = existingById[scopedId]
                if (existing != null) {
                    if (promoSet && (existing.rarity == "Unknown" || existing.rarity.isBlank())) {
                        existing.copy(rarity = "Black Star Promos")
                    } else {
                        existing
                    }
                } else {
                    CardCatalogEntity(
                        cardId = scopedId,
                        setId = targetScopedSetId,
                        setName = setDetail.name,
                        localId = brief.localId,
                        setCardCount = official,
                        displayNumber = formatDisplayNumber(brief.localId, official),
                        name = brief.name,
                        rarity = if (promoSet) "Black Star Promos" else "Unknown",
                        imageUrl = brief.image,
                        hasNormal = !promoSet,
                        hasHolo = promoSet,
                        hasReverse = false,
                        language = apiLang,
                        apiCardId = brief.id
                    )
                }
            }
            cardCatalogDao.upsertCards(mapped)
            setDao.markSetSynced(targetScopedSetId, true)
            mapped.size
        }
    }

    suspend fun fetchCardDetailAndCache(cardId: String): CardCatalogEntity? = withContext(Dispatchers.IO) {
        val local = cardCatalogDao.getCardById(cardId)
        val apiLang = local?.language ?: inferApiLanguageFromScopedId(cardId)
        val apiCardId = local?.effectiveApiCardId() ?: cardId.substringAfter(":")
        val remote = runCatching { tcgdexApi.getCardDetail(apiLang, apiCardId) }.getOrNull()
        if (remote != null) {
            sessionDetailCheckedCardIds.add(cardId)
            val merged = remote.toEntity(
                apiLang = apiLang,
                scopedSetIdOverride = local?.setId,
                existingFallback = local
            )
            cardCatalogDao.upsertCard(merged)
            merged
        } else {
            local
        }
    }

    suspend fun hydrateSetCardDetails(
        setId: String,
        force: Boolean = false,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        val rawPending = if (force) {
            cardCatalogDao.getCardsBySetIdOnce(setId).also { list ->
                list.forEach { sessionDetailCheckedCardIds.remove(it.cardId) }
            }
        } else {
            cardCatalogDao.getCardsMissingDetailsInSet(setId)
                .filterNot { sessionDetailCheckedCardIds.contains(it.cardId) }
        }
        val pending = rawPending.sortedWith(CardSortUtils::compareByNumber)
        val total = pending.size
        if (total == 0) return@withContext
        val ownedIds = collectionDao.getOwnedCardIds().toSet()
        var anyOwnedUpdated = false
        var done = 0
        onProgress(0, total)
        for (chunk in pending.chunked(12)) {
            val updated = coroutineScope {
                chunk.map { card ->
                    async {
                        runCatching {
                            val apiLang = card.language.ifBlank { inferApiLanguageFromScopedId(card.cardId) }
                            val apiCardId = card.effectiveApiCardId()
                            val detail = tcgdexApi.getCardDetail(apiLang, apiCardId)
                            sessionDetailCheckedCardIds.add(card.cardId)
                            detail.toEntity(
                                apiLang = apiLang,
                                scopedSetIdOverride = card.setId,
                                existingFallback = card
                            )
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
            if (updated.isNotEmpty()) {
                cardCatalogDao.upsertCards(updated)
                if (updated.any { ownedIds.contains(it.cardId) }) {
                    anyOwnedUpdated = true
                }
            }
            done += chunk.size
            onProgress(done.coerceAtMost(total), total)
        }
        if (anyOwnedUpdated) {
            recordTodaySnapshot()
        }
    }

    suspend fun hydrateCardsMissingPrices(
        cards: List<CardCatalogEntity>,
        force: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        val pending = cards
            .distinctBy { it.cardId }
            .filter { card ->
                force || (card.priceUpdatedAt == 0L && !sessionDetailCheckedCardIds.contains(card.cardId))
            }
        if (pending.isEmpty()) return@withContext 0

        val ownedIds = collectionDao.getOwnedCardIds().toSet()
        var totalUpdated = 0
        var anyOwnedUpdated = false

        for (chunk in pending.chunked(10)) {
            val updated = coroutineScope {
                chunk.map { card ->
                    async {
                        runCatching {
                            val apiLang = card.language.ifBlank { inferApiLanguageFromScopedId(card.cardId) }
                            val apiCardId = card.effectiveApiCardId()
                            val detail = tcgdexApi.getCardDetail(apiLang, apiCardId)
                            sessionDetailCheckedCardIds.add(card.cardId)
                            detail.toEntity(
                                apiLang = apiLang,
                                scopedSetIdOverride = card.setId,
                                existingFallback = card
                            )
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
            if (updated.isNotEmpty()) {
                cardCatalogDao.upsertCards(updated)
                totalUpdated += updated.size
                if (updated.any { ownedIds.contains(it.cardId) }) {
                    anyOwnedUpdated = true
                }
            }
        }
        if (anyOwnedUpdated) {
            recordTodaySnapshot()
        }
        totalUpdated
    }

    suspend fun syncIfStaleOnLaunch(staleThresholdHours: Long = 8L) {
        ensureTodaySnapshotIfHasCards()
        val prefs = preferences.getSnapshot()
        val now = System.currentTimeMillis()
        val elapsedMillis = now - prefs.lastPriceSyncMillis
        val thresholdMillis = staleThresholdHours * 3_600_000L
        if (prefs.lastPriceSyncMillis == 0L || elapsedMillis >= thresholdMillis) {
            syncPricesAndRates(force = false)
        }
    }

    suspend fun syncPricesAndRates(force: Boolean = true): Result<Unit> = withContext(Dispatchers.IO) {
        _syncStatus.value = _syncStatus.value.copy(
            isSyncing = true,
            isOfflineOrError = false,
            message = "Aktualizacja kursu NBP i cen Cardmarket…"
        )
        var anyFailure = false

        // 1. NBP EUR/PLN rate (keeps last saved rate on error)
        runCatching {
            val nbp = nbpApi.getEurMidRate()
            val rate = nbp.rates.firstOrNull()
            if (rate != null && rate.mid > 0.0) {
                preferences.updateNbpRate(rate.mid, rate.effectiveDate)
            }
        }.onFailure {
            anyFailure = true
        }

        // 2. Refresh owned cards from TCGdex (never zero out existing prices!)
        val ownedIds = collectionDao.getOwnedCardIds()
        for (cardId in ownedIds) {
            val ok = refreshSingleCardPriceInternal(cardId, updateSnapshot = false)
            if (!ok) anyFailure = true
            delay(120L)
        }

        // 3. Record today's daily snapshot
        recordTodaySnapshot()

        val now = System.currentTimeMillis()
        if (!anyFailure || force) {
            if (!anyFailure) {
                preferences.updateLastPriceSync(now)
            }
        }
        val latestSync = preferences.getSnapshot().lastPriceSyncMillis
        _syncStatus.value = SyncStatus(
            isSyncing = false,
            isOfflineOrError = anyFailure,
            lastUpdatedMillis = latestSync,
            message = if (anyFailure) {
                "Tryb offline lub częściowy błąd API — zachowano ostatnie znane ceny."
            } else {
                "Zaktualizowano wyceny Cardmarket Trend oraz kurs NBP."
            }
        )
        if (anyFailure) Result.failure(IllegalStateException("Częściowy błąd synchronizacji"))
        else Result.success(Unit)
    }

    private suspend fun refreshSingleCardPriceInternal(
        cardId: String,
        updateSnapshot: Boolean = true
    ): Boolean {
        return runCatching {
            val existing = cardCatalogDao.getCardById(cardId)
            val apiLang = existing?.language ?: inferApiLanguageFromScopedId(cardId)
            val apiCardId = existing?.effectiveApiCardId() ?: cardId.substringAfter(":")
            val dto = tcgdexApi.getCardDetail(apiLang, apiCardId)
            val cm = dto.pricing?.cardmarket
            if (existing == null) {
                cardCatalogDao.upsertCard(dto.toEntity(apiLang = apiLang))
            } else {
                // Safe non-zeroing update: only overwrite when API returns positive or non-null values
                val newTrend = cm?.trend?.takeIf { it > 0.0 }
                val newTrendHolo = cm?.trendHolo?.takeIf { it > 0.0 }
                val newAvg7 = cm?.avg7?.takeIf { it > 0.0 }
                val newLow = cm?.low?.takeIf { it > 0.0 }
                val newLowHolo = cm?.lowHolo?.takeIf { it > 0.0 }
                cardCatalogDao.upsertCard(
                    existing.copy(
                        rarity = dto.rarity ?: existing.rarity,
                        imageUrl = dto.image ?: existing.imageUrl,
                        hasNormal = dto.variants?.normal ?: existing.hasNormal,
                        hasHolo = dto.variants?.holo ?: existing.hasHolo,
                        hasReverse = dto.variants?.reverse ?: existing.hasReverse,
                        hasFirstEdition = dto.variants?.firstEdition ?: existing.hasFirstEdition,
                        trendEur = newTrend ?: existing.trendEur,
                        trendHoloEur = newTrendHolo ?: existing.trendHoloEur,
                        avg7Eur = newAvg7 ?: existing.avg7Eur,
                        lowEur = newLow ?: existing.lowEur,
                        lowHoloEur = newLowHolo ?: existing.lowHoloEur,
                        cardmarketUpdated = cm?.updated ?: existing.cardmarketUpdated,
                        priceUpdatedAt = if (newTrend != null || newTrendHolo != null || newLow != null || newLowHolo != null) {
                            System.currentTimeMillis()
                        } else {
                            existing.priceUpdatedAt
                        }
                    )
                )
            }
            if (updateSnapshot) {
                recordTodaySnapshot()
            }
            true
        }.getOrDefault(false)
    }

    suspend fun findCardForOcr(
        fullNumber: String?,
        localNumber: String?,
        setCodeHint: String? = null,
        expectedSetCount: Int? = null
    ): CardCatalogEntity? {
        val resolution = findCardForOcrResolution(
            ParsedOcrFrame(
                fullNumber = fullNumber,
                localNumber = localNumber,
                setCodeHint = setCodeHint,
                expectedSetCount = expectedSetCount,
                normalizedFullNumber = fullNumber?.let(CardOcrParser::normalizeCardCode),
                normalizedLocalNumber = localNumber?.let(CardOcrParser::normalizeCardCode)
            )
        )
        return when (resolution) {
            is OcrMatchResolution.Confident -> resolution.candidate.card
            is OcrMatchResolution.Ambiguous -> resolution.candidates.firstOrNull()?.card
            OcrMatchResolution.FilteredBasicEnergy, OcrMatchResolution.NoMatch -> null
        }
    }

    suspend fun findCardForOcrResolution(parsed: ParsedOcrFrame): OcrMatchResolution {
        return withContext(Dispatchers.IO) {
            val cleanFull = parsed.fullNumber?.trim().orEmpty()
            val cleanLocal = parsed.localNumber?.trim().orEmpty()
            val cleanLatinNameTokens = parsed.nameCandidates
                .filter { !OcrCandidateScorer.containsCjkOrKana(it) }
                .map { OcrCandidateScorer.normalizeNameText(it) }
                .filter { it.length >= 4 }
            val cleanCjkNameTokens = parsed.nameCandidates
                .filter { OcrCandidateScorer.containsCjkOrKana(it) }
                .map { OcrCandidateScorer.normalizeCjkNameText(it) }
                .filter { it.length >= 2 }

            if (cleanFull.isEmpty() && cleanLocal.isEmpty() &&
                cleanLatinNameTokens.isEmpty() && cleanCjkNameTokens.isEmpty()
            ) {
                return@withContext OcrMatchResolution.NoMatch
            }

            val enabledLangs = preferences.getSnapshot().orderedEnabledLanguages()
            val (targetLocalLanguages, remoteApiLanguages) = resolveOcrSearchLanguages(
                parsed = parsed,
                enabledLanguages = enabledLangs
            )

            val localVariants = buildLocalCodeVariants(cleanLocal, parsed.setCodeHint)
            val fullVariants = buildFullCodeVariants(
                full = cleanFull,
                localVariants = localVariants,
                expectedSetCount = parsed.expectedSetCount,
                rawSetDenominator = parsed.rawSetDenominator
            )
            val preferredSetIds = resolvePreferredSetIds(parsed.setCodeHint)

            val enabledLangSet = enabledLangs.toSet()
            val allSets = setDao.getAllSetsOnce().filter {
                PhysicalSetFilter.isPhysicalSet(it) && it.cardLanguage() in enabledLangSet
            }
            val countMatchingSetIds = if (parsed.expectedSetCount != null && parsed.expectedSetCount > 0) {
                allSets.filter { it.officialCount == parsed.expectedSetCount }
                    .map { it.effectiveApiSetId().lowercase() }
                    .toSet()
            } else {
                emptySet()
            }

            val localCodeMatches = if (fullVariants.isNotEmpty() || localVariants.isNotEmpty()) {
                cardCatalogDao.findByOcrCodeCandidates(
                    fullCandidates = fullVariants.ifEmpty { listOf("__none__") },
                    localCandidates = localVariants.ifEmpty { listOf("__none__") },
                    languages = targetLocalLanguages
                )
            } else {
                emptyList()
            }

            val localNameMatches = if (localCodeMatches.isEmpty()) {
                val primaryCjkToken = cleanCjkNameTokens.firstOrNull().orEmpty()
                val primaryLatinToken = cleanLatinNameTokens.firstOrNull()?.split(" ")?.firstOrNull().orEmpty()
                when {
                    primaryCjkToken.length >= 2 -> cardCatalogDao.findByNameSnippetOnce(
                        nameToken = primaryCjkToken.take(4),
                        languages = targetLocalLanguages
                    )
                    primaryLatinToken.length >= 4 -> cardCatalogDao.findByNameSnippetOnce(
                        nameToken = primaryLatinToken,
                        languages = targetLocalLanguages
                    )
                    else -> emptyList()
                }
            } else {
                emptyList()
            }

            val localPool = (localCodeMatches + localNameMatches).distinctBy { it.cardId }
            val localResolution = OcrCandidateScorer.evaluate(
                parsed = parsed,
                rawCandidates = localPool,
                preferredSetIds = preferredSetIds,
                countMatchingSetIds = countMatchingSetIds
            )
            if (localResolution is OcrMatchResolution.Confident ||
                localResolution is OcrMatchResolution.FilteredBasicEnergy
            ) {
                return@withContext localResolution
            }

            val queryVariants = buildRemoteQueryVariants(cleanLocal, parsed.setCodeHint)
            val remoteBriefsWithLang = coroutineScope {
                remoteApiLanguages.map { apiLang ->
                    async {
                        val briefs = runCatching {
                            val byCode = queryVariants.flatMap { q ->
                                runCatching { tcgdexApi.searchCardsByLocalId(apiLang, q) }.getOrDefault(emptyList())
                            }
                            val byName = if (byCode.isEmpty()) {
                                val queryName = parsed.nameCandidates.firstOrNull { cand ->
                                    if (OcrCandidateScorer.containsCjkOrKana(cand)) cand.length >= 2 else cand.length >= 4
                                }.orEmpty()
                                if (queryName.isNotEmpty()) {
                                    runCatching { tcgdexApi.searchCardsByName(apiLang, queryName) }.getOrDefault(emptyList())
                                } else {
                                    emptyList()
                                }
                            } else {
                                emptyList()
                            }
                            (byCode + byName).distinctBy { it.id }
                        }.getOrDefault(emptyList())
                        briefs.map { apiLang to it }
                    }
                }.awaitAll().flatten()
            }

            val physicalRemoteBriefs = remoteBriefsWithLang.filter { (_, brief) ->
                val candidateSetId = brief.id.removeSuffix("-${brief.localId}")
                PhysicalSetFilter.isPhysicalSet(setId = candidateSetId, logoUrl = brief.image)
            }
            if (physicalRemoteBriefs.isEmpty()) {
                return@withContext localResolution
            }

            val localVariantSet = localVariants.map { it.lowercase() }.toSet()
            val scoredBriefs = physicalRemoteBriefs.map { (apiLang, brief) ->
                val candidateSetId = brief.id.removeSuffix("-${brief.localId}").lowercase()
                var briefScore = 0
                if (candidateSetId in preferredSetIds) briefScore += 110
                if (candidateSetId in countMatchingSetIds) briefScore += 75
                if (brief.localId.lowercase() in localVariantSet) briefScore += 35
                if (OcrCandidateScorer.containsCjkOrKana(brief.name) && cleanCjkNameTokens.isNotEmpty()) {
                    val sim = OcrCandidateScorer.bestCjkNameSimilarity(
                        OcrCandidateScorer.normalizeCjkNameText(brief.name),
                        cleanCjkNameTokens
                    )
                    if (sim >= 0.70) briefScore += (sim * 60).toInt()
                } else if (cleanLatinNameTokens.isNotEmpty()) {
                    val sim = OcrCandidateScorer.bestNameSimilarity(
                        OcrCandidateScorer.normalizeNameText(brief.name),
                        cleanLatinNameTokens
                    )
                    if (sim >= 0.72) briefScore += (sim * 60).toInt()
                }
                Triple(apiLang, brief, briefScore)
            }.sortedByDescending { it.third }

            val detailedCandidates = coroutineScope {
                scoredBriefs.take(8).map { (apiLang, brief, _) ->
                    async {
                        val existing = cardCatalogDao.getCardById(scopedCardId(apiLang, brief.id))
                        runCatching {
                            val detail = tcgdexApi.getCardDetail(apiLang, brief.id)
                            if (detail.isPhysicalSetCard()) {
                                detail.toEntity(apiLang = apiLang, existingFallback = existing)
                            } else {
                                null
                            }
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }

            if (detailedCandidates.isNotEmpty()) {
                cardCatalogDao.upsertCards(detailedCandidates)
            }

            val combinedPool = (localPool + detailedCandidates).distinctBy { it.cardId }
            OcrCandidateScorer.evaluate(
                parsed = parsed,
                rawCandidates = combinedPool,
                preferredSetIds = preferredSetIds,
                countMatchingSetIds = countMatchingSetIds
            )
        }
    }

    private fun buildLocalCodeVariants(local: String, setCodeHint: String?): List<String> {
        val raw = local.trim().lowercase()
        if (raw.isEmpty()) return emptyList()
        val results = LinkedHashSet<String>()
        results.add(raw)
        val normalized = CardOcrParser.normalizeCardCode(raw).lowercase()
        if (normalized.isNotEmpty()) results.add(normalized)
        val stripped = raw.trimStart('0').ifEmpty { "0" }
        results.add(stripped)
        if (raw.all { it.isDigit() }) {
            results.add(raw.padStart(3, '0'))
            results.add(raw.padStart(2, '0'))
        } else {
            val alphaDigits = Regex("""^([a-z]+)0*(\d+)$""").find(raw)
            if (alphaDigits != null) {
                val prefix = alphaDigits.groupValues[1]
                val digits = alphaDigits.groupValues[2]
                results.add("$prefix$digits")
                results.add("$prefix${digits.padStart(2, '0')}")
                results.add("$prefix${digits.padStart(3, '0')}")
                results.add(digits)
                results.add(digits.padStart(3, '0'))
            }
            if (!setCodeHint.isNullOrBlank()) {
                val hintLower = setCodeHint.lowercase()
                val digitsOnly = raw.removePrefix(hintLower).trim()
                if (digitsOnly.isNotEmpty() && digitsOnly.all { it.isDigit() }) {
                    results.add(digitsOnly)
                    results.add(digitsOnly.trimStart('0').ifEmpty { "0" })
                    results.add(digitsOnly.padStart(3, '0'))
                    results.add("$hintLower$digitsOnly")
                    results.add("$hintLower${digitsOnly.padStart(3, '0')}")
                }
            }
        }
        return results.toList()
    }

    private fun buildFullCodeVariants(
        full: String,
        localVariants: List<String>,
        expectedSetCount: Int?,
        rawSetDenominator: String? = null
    ): List<String> {
        val results = LinkedHashSet<String>()
        if (full.isNotBlank()) {
            results.add(full.trim().lowercase())
            results.add(CardOcrParser.normalizeCardCode(full).lowercase())
        }
        if (expectedSetCount != null && expectedSetCount > 0) {
            val countStr = expectedSetCount.toString()
            val countPadded = countStr.padStart(3, '0')
            for (lv in localVariants) {
                results.add("$lv/$countStr")
                results.add("$lv/$countPadded")
            }
        } else if (!rawSetDenominator.isNullOrBlank()) {
            val denomLower = rawSetDenominator.trim().lowercase()
            for (lv in localVariants) {
                results.add("$lv/$denomLower")
            }
        }
        return results.toList()
    }

    private fun buildRemoteQueryVariants(local: String, setCodeHint: String?): List<String> {
        val clean = local.trim()
        if (clean.isEmpty()) return emptyList()
        val results = LinkedHashSet<String>()
        results.add(clean)
        val norm = CardOcrParser.normalizeCardCode(clean)
        if (norm.isNotEmpty()) results.add(norm)
        if (clean.all { it.isDigit() }) {
            results.add(clean.padStart(3, '0'))
            results.add(clean.trimStart('0').ifEmpty { "0" })
        } else {
            results.add(clean.uppercase())
            val prefix = setCodeHint?.uppercase()
            if (prefix != null && clean.uppercase().startsWith(prefix)) {
                val digits = clean.substring(prefix.length)
                if (digits.isNotEmpty()) {
                    results.add(digits)
                    results.add(digits.padStart(3, '0'))
                }
            } else {
                val trailingDigits = Regex("""^[A-Za-z]+0*(\d+)$""").find(clean)?.groupValues?.get(1)
                if (!trailingDigits.isNullOrEmpty()) {
                    results.add(trailingDigits)
                    results.add(trailingDigits.padStart(3, '0'))
                }
            }
        }
        return results.take(4).toList()
    }

    private fun resolvePreferredSetIds(setCodeHint: String?): Set<String> {
        val code = setCodeHint?.trim()?.uppercase() ?: return emptySet()
        return when (code) {
            "SVP" -> setOf("svp")
            "SWSH" -> setOf("swshp")
            "MEP" -> setOf("mep")
            "SMP", "SM" -> setOf("smp")
            "XYP", "XY" -> setOf("xyp")
            "BWP", "BW" -> setOf("bwp")
            "SVI" -> setOf("sv01")
            "PAL" -> setOf("sv02")
            "OBF" -> setOf("sv03")
            "MEW" -> setOf("sv03.5")
            "PAR" -> setOf("sv04")
            "PAF" -> setOf("sv04.5")
            "TEF" -> setOf("sv05")
            "TWM" -> setOf("sv06")
            "SFA" -> setOf("sv06.5")
            "SCR" -> setOf("sv07")
            "SSP" -> setOf("sv08")
            "PRE" -> setOf("sv08.5")
            "JTG" -> setOf("sv09")
            "DRI" -> setOf("sv10")
            "30TH" -> setOf("30th")
            else -> setOf(code.lowercase())
        }
    }

    suspend fun exportBackupToUri(context: Context, uri: Uri): Result<Int> {
        return withContext(Dispatchers.IO) {
            val items = collectionDao.getCollectionWithCardsOnce()
            val snapshots = snapshotDao.getAllSnapshotsOnce()
            val prefs = preferences.getSnapshot()
            val payload = BackupPayloadDto(
                schemaVersion = 1,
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
                        imageUrl = pair.card.imageUrl,
                        hasNormal = pair.card.hasNormal,
                        hasHolo = pair.card.hasHolo,
                        hasReverse = pair.card.hasReverse,
                        hasFirstEdition = pair.card.hasFirstEdition,
                        trendEur = pair.card.trendEur,
                        trendHoloEur = pair.card.trendHoloEur,
                        lowHoloEur = pair.card.lowHoloEur,
                        variant = pair.item.variant,
                        condition = pair.item.condition,
                        quantity = pair.item.quantity,
                        purchasePricePln = pair.item.purchasePricePln,
                        addedAt = pair.item.addedAt,
                        language = pair.card.language,
                        apiCardId = pair.card.effectiveApiCardId()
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
            backupManager.writeToUri(context, uri, json).map { items.size }
        }
    }

    suspend fun importBackupFromUri(context: Context, uri: Uri, replaceExisting: Boolean): Result<Int> {
        return withContext(Dispatchers.IO) {
            val parsed = backupManager.readFromUri(context, uri).getOrElse {
                return@withContext Result.failure(it)
            }
            if (replaceExisting) {
                collectionDao.clearCollection()
                snapshotDao.clearSnapshots()
            }
            val catalogCards = parsed.items.map { it.toCatalogEntity() }.distinctBy { it.cardId }
            if (catalogCards.isNotEmpty()) {
                cardCatalogDao.upsertCards(catalogCards)
            }
            val collectionItems = parsed.items.map { it.toCollectionEntity() }
            if (collectionItems.isNotEmpty()) {
                collectionDao.insertItems(collectionItems)
            }
            val snapshots = parsed.snapshots.map { it.toEntity() }
            if (snapshots.isNotEmpty()) {
                snapshotDao.upsertSnapshots(snapshots)
            }
            if (parsed.eurPlnRate > 0.0) {
                preferences.updateNbpRate(parsed.eurPlnRate, null)
            }
            recordTodaySnapshot()
            Result.success(collectionItems.size)
        }
    }

    suspend fun ensureTodaySnapshotIfHasCards() {
        withContext(Dispatchers.IO) {
            if (collectionDao.getOwnedCardIds().isNotEmpty()) {
                recordTodaySnapshot()
            }
        }
    }

    suspend fun recordTodaySnapshot() {
        val items = collectionDao.getCollectionWithCardsOnce()
        if (items.isEmpty() && snapshotDao.getAllSnapshotsOnce().isEmpty()) {
            return
        }
        val prefs = preferences.getSnapshot()
        val summary = buildPortfolioSummary(items, prefs)
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        snapshotDao.upsertSnapshot(
            PortfolioSnapshotEntity(
                dateKey = todayKey,
                totalValuePln = summary.totalValuePln,
                totalValueEur = summary.totalValueEur,
                totalCostPln = summary.totalCostPln,
                eurPlnRate = prefs.eurPlnRate,
                totalCardsCount = summary.totalCopies,
                recordedAt = System.currentTimeMillis()
            )
        )
    }

    private fun buildGroupedCards(
        items: List<CollectionItemWithCard>,
        eurPlnRate: Double,
        priceType: CardmarketPriceType
    ): List<GroupedCollectionCard> {
        return items.groupBy { it.card.cardId }.values.map { group ->
            val card = group.first().card
            val entryDetails = group.map { row ->
                val variant = runCatching { CardVariant.valueOf(row.item.variant) }.getOrDefault(CardVariant.NORMAL)
                val unitEur = card.priceEurForVariant(variant, priceType)
                val unitPln = unitEur * eurPlnRate
                val qty = row.item.quantity.coerceAtLeast(1)
                val valEur = unitEur * qty
                val valPln = unitPln * qty
                val costPln = row.item.purchasePricePln.coerceAtLeast(0.0) * qty
                val plPln = valPln - costPln
                val plPct = if (costPln > 0.0) (plPln / costPln) * 100.0 else if (valPln > 0.0) 100.0 else 0.0
                CollectionEntryDetail(
                    item = row.item,
                    unitPriceEur = unitEur,
                    unitPricePln = unitPln,
                    totalValueEur = valEur,
                    totalValuePln = valPln,
                    totalCostPln = costPln,
                    profitLossPln = plPln,
                    profitLossPercent = plPct
                )
            }
            val totalQty = entryDetails.sumOf { it.item.quantity }
            val totalValEur = entryDetails.sumOf { it.totalValueEur }
            val totalValPln = entryDetails.sumOf { it.totalValuePln }
            val totalCostPln = entryDetails.sumOf { it.totalCostPln }
            val plPln = totalValPln - totalCostPln
            val plPct = if (totalCostPln > 0.0) (plPln / totalCostPln) * 100.0 else if (totalValPln > 0.0) 100.0 else 0.0
            val avgUnitEur = if (totalQty > 0) totalValEur / totalQty else 0.0
            val avgUnitPln = if (totalQty > 0) totalValPln / totalQty else 0.0
            GroupedCollectionCard(
                card = card,
                entries = entryDetails,
                totalQuantity = totalQty,
                unitDisplayPriceEur = avgUnitEur,
                unitDisplayPricePln = avgUnitPln,
                totalValueEur = totalValEur,
                totalValuePln = totalValPln,
                totalCostPln = totalCostPln,
                profitLossPln = plPln,
                profitLossPercent = plPct
            )
        }.sortedByDescending { it.totalValuePln }
    }

    private fun buildPortfolioSummary(
        items: List<CollectionItemWithCard>,
        prefs: VaultPrefsSnapshot
    ): PortfolioSummary {
        var totalValEur = 0.0
        var totalCostPln = 0.0
        var totalCopies = 0
        val rarityMap = mutableMapOf<String, Int>()
        val finishMap = mutableMapOf<CardVariant, Int>()
        val uniqueIds = mutableSetOf<String>()

        for (row in items) {
            val qty = row.item.quantity.coerceAtLeast(1)
            val variant = runCatching { CardVariant.valueOf(row.item.variant) }.getOrDefault(CardVariant.NORMAL)
            val unitEur = row.card.priceEurForVariant(variant, prefs.cardmarketPriceType)
            totalValEur += unitEur * qty
            totalCostPln += row.item.purchasePricePln.coerceAtLeast(0.0) * qty
            totalCopies += qty
            uniqueIds.add(row.card.cardId)

            val bucket = row.card.normalizedRarityBucket()
            rarityMap[bucket] = (rarityMap[bucket] ?: 0) + qty
            finishMap[variant] = (finishMap[variant] ?: 0) + qty
        }

        val totalValPln = totalValEur * prefs.eurPlnRate
        val plPln = totalValPln - totalCostPln
        val plPct = if (totalCostPln > 0.0) {
            (plPln / totalCostPln) * 100.0
        } else if (totalValPln > 0.0) {
            100.0
        } else {
            0.0
        }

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
            totalValuePln = totalValPln,
            totalValueEur = totalValEur,
            totalCostPln = totalCostPln,
            profitLossPln = plPln,
            profitLossPercent = plPct,
            totalCopies = totalCopies,
            uniqueCards = uniqueIds.size,
            eurPlnRate = prefs.eurPlnRate,
            nbpEffectiveDate = prefs.nbpEffectiveDate,
            lastPriceSyncMillis = prefs.lastPriceSyncMillis,
            priceType = prefs.cardmarketPriceType,
            rarityBreakdown = rarityBreakdown,
            finishBreakdown = finishBreakdown
        )
    }

    private fun TcgdexCardDetailDto.toEntity(
        apiLang: String = "en",
        scopedSetIdOverride: String? = null,
        existingFallback: CardCatalogEntity? = null
    ): CardCatalogEntity {
        val resolvedApiSetId = set?.id ?: existingFallback?.effectiveApiSetId() ?: id.substringBefore("-")
        val resolvedScopedSetId = scopedSetIdOverride ?: existingFallback?.setId ?: scopedSetId(apiLang, resolvedApiSetId)
        val resolvedScopedCardId = existingFallback?.cardId ?: scopedCardId(apiLang, id)
        val resolvedSetName = set?.name ?: existingFallback?.setName ?: resolvedApiSetId.uppercase()
        val officialCount = set?.cardCount?.official ?: existingFallback?.setCardCount ?: 0
        val cm = pricing?.cardmarket
        val newTrend = cm?.trend?.takeIf { it > 0.0 } ?: existingFallback?.trendEur
        val newTrendHolo = cm?.trendHolo?.takeIf { it > 0.0 } ?: existingFallback?.trendHoloEur
        val promoSet = isPromoSetIdOrName(resolvedApiSetId, resolvedSetName)
        val rawRarity = rarity ?: existingFallback?.rarity
        val resolvedRarity = when {
            promoSet && (rawRarity.isNullOrBlank() || rawRarity.equals("Unknown", true) || rawRarity.equals("None", true)) -> "Black Star Promos"
            !rawRarity.isNullOrBlank() -> rawRarity
            else -> "Common"
        }
        return CardCatalogEntity(
            cardId = resolvedScopedCardId,
            setId = resolvedScopedSetId,
            setName = resolvedSetName,
            localId = localId,
            setCardCount = officialCount,
            displayNumber = formatDisplayNumber(localId, officialCount),
            name = name,
            rarity = resolvedRarity,
            category = category ?: existingFallback?.category ?: "Pokemon",
            imageUrl = image ?: existingFallback?.imageUrl,
            hasNormal = variants?.normal ?: existingFallback?.hasNormal ?: !promoSet,
            hasHolo = variants?.holo ?: existingFallback?.hasHolo ?: promoSet,
            hasReverse = variants?.reverse ?: existingFallback?.hasReverse ?: false,
            hasFirstEdition = variants?.firstEdition ?: existingFallback?.hasFirstEdition ?: false,
            trendEur = newTrend,
            trendHoloEur = newTrendHolo,
            avg7Eur = cm?.avg7?.takeIf { it > 0.0 } ?: existingFallback?.avg7Eur,
            lowEur = cm?.low?.takeIf { it > 0.0 } ?: existingFallback?.lowEur,
            lowHoloEur = cm?.lowHolo?.takeIf { it > 0.0 } ?: existingFallback?.lowHoloEur,
            cardmarketUpdated = cm?.updated ?: existingFallback?.cardmarketUpdated,
            priceUpdatedAt = if (
                (cm?.trend ?: 0.0) > 0.0 ||
                (cm?.trendHolo ?: 0.0) > 0.0 ||
                (cm?.low ?: 0.0) > 0.0 ||
                (cm?.lowHolo ?: 0.0) > 0.0
            ) {
                System.currentTimeMillis()
            } else {
                existingFallback?.priceUpdatedAt ?: 0L
            },
            language = existingFallback?.language ?: apiLang,
            apiCardId = existingFallback?.apiCardId?.takeIf { it.isNotBlank() } ?: id
        )
    }

    private fun TcgdexSetBriefDto.isPhysicalSet(): Boolean = PhysicalSetFilter.isPhysicalSet(
        setId = id,
        setName = name,
        serieId = serie?.id,
        serieName = serie?.name,
        logoUrl = logo,
        symbolUrl = symbol
    )

    private fun TcgdexSetDetailDto.isPhysicalSet(): Boolean = PhysicalSetFilter.isPhysicalSet(
        setId = id,
        setName = name,
        serieId = serie?.id,
        serieName = serie?.name,
        logoUrl = logo,
        symbolUrl = symbol
    )

    private fun TcgdexCardDetailDto.isPhysicalSetCard(): Boolean {
        val resolvedSetId = set?.id ?: id.removeSuffix("-$localId").ifBlank { id.substringBefore("-") }
        return PhysicalSetFilter.isPhysicalSet(
            setId = resolvedSetId,
            setName = set?.name,
            serieId = set?.serie?.id,
            serieName = set?.serie?.name,
            logoUrl = image
        )
    }

    private fun isPromoSetIdOrName(setId: String, setName: String): Boolean {
        val idLower = setId.lowercase()
        val nameLower = setName.lowercase()
        return nameLower.contains("promo") || idLower.endsWith("p")
    }

    private fun formatDisplayNumber(localId: String, officialCount: Int): String {
        return if (officialCount > 0 && localId.all { it.isDigit() }) {
            val width = maxOf(3, officialCount.toString().length)
            "${localId.padStart(width, '0')}/${officialCount.toString().padStart(width, '0')}"
        } else if (officialCount > 0 && !localId.contains("/") && !localId.any { it.isLetter() }) {
            "$localId/$officialCount"
        } else {
            localId
        }
    }
}

internal fun resolveOcrSearchLanguages(
    parsed: ParsedOcrFrame,
    enabledLanguages: List<CardLanguage>
): Pair<List<String>, List<String>> {
    val orderedEnabled = CardLanguage.entries
        .filter { it in enabledLanguages }
        .ifEmpty { listOf(CardLanguage.ENGLISH) }

    if (orderedEnabled.size == 1) {
        val singleApiLangs = orderedEnabled.first().apiLanguages
        return singleApiLangs to singleApiLangs
    }

    val denomUpper = parsed.rawSetDenominator?.trim()?.uppercase().orEmpty()
    val isJaPromoDenom = Regex("""^(?:SV|S|SM|XY|BW|DPT|DP|L|ADV|PCG|M)-P$""").matches(denomUpper)
    val hasEn = CardLanguage.ENGLISH in orderedEnabled
    val hasJa = CardLanguage.JAPANESE in orderedEnabled
    val hasZh = CardLanguage.CHINESE in orderedEnabled
    val allEnabledApi = orderedEnabled.flatMap { it.apiLanguages }

    return when {
        (parsed.detectedTitleScript == OcrTitleScript.JAPANESE || isJaPromoDenom) && hasJa -> {
            val local = buildList {
                add("ja")
                if (hasEn) add("en")
            }
            local to listOf("ja")
        }
        parsed.detectedTitleScript == OcrTitleScript.CHINESE && hasZh -> {
            val local = buildList {
                addAll(CardLanguage.CHINESE.apiLanguages)
                if (hasEn) add("en")
            }
            local to CardLanguage.CHINESE.apiLanguages
        }
        (parsed.detectedTitleScript == OcrTitleScript.JAPANESE || isJaPromoDenom) && hasZh -> {
            val local = buildList {
                addAll(CardLanguage.CHINESE.apiLanguages)
                if (hasEn) add("en")
            }
            local to CardLanguage.CHINESE.apiLanguages
        }
        parsed.detectedTitleScript == OcrTitleScript.CHINESE && hasJa -> {
            val local = buildList {
                add("ja")
                if (hasEn) add("en")
            }
            local to listOf("ja")
        }
        parsed.detectedTitleScript == OcrTitleScript.LATIN && hasEn -> {
            listOf("en") to listOf("en")
        }
        hasEn && parsed.detectedTitleScript == OcrTitleScript.NONE -> {
            listOf("en") to listOf("en")
        }
        else -> allEnabledApi to allEnabledApi
    }
}
