package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.CardCatalogDao
import com.example.data.local.CardCatalogEntity
import com.example.data.local.CollectionDao
import com.example.data.local.CollectionItemEntity
import com.example.data.local.CollectionItemWithCard
import com.example.data.local.PortfolioSnapshotEntity
import com.example.data.local.SealedProductDao
import com.example.data.local.SealedProductEntity
import com.example.data.local.SetDao
import com.example.data.local.SetEntity
import com.example.data.local.SetOwnedCountTuple
import com.example.data.local.SnapshotDao
import com.example.data.local.VaultPreferences
import com.example.data.local.VaultPrefsSnapshot
import com.example.data.source.DatabaseImportStats
import com.example.data.source.DatabaseZipImporter
import com.example.domain.model.CardCondition
import com.example.domain.model.CardLanguage
import com.example.domain.model.CardVariant
import com.example.domain.model.ChartPoint
import com.example.domain.model.CollectionEntryDetail
import com.example.domain.model.FinishBreakdownItem
import com.example.domain.model.GroupedCollectionCard
import com.example.domain.model.OcrMatchResolution
import com.example.domain.model.PhysicalSetFilter
import com.example.domain.model.PortfolioSummary
import com.example.domain.model.RarityBreakdownItem
import com.example.domain.model.buildCardSearchQueryParts
import com.example.domain.model.cardLanguage
import com.example.domain.model.effectiveApiCardId
import com.example.domain.model.effectiveApiSetId
import com.example.domain.model.normalizedRarityBucket
import com.example.domain.model.rarityDisplayPriority
import com.example.scanner.CardOcrParser
import com.example.scanner.OcrCandidateScorer
import com.example.scanner.OcrTitleScript
import com.example.scanner.ParsedOcrFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

class PokeVaultRepository(
    private val setDao: SetDao,
    private val cardCatalogDao: CardCatalogDao,
    private val sealedProductDao: SealedProductDao,
    private val collectionDao: CollectionDao,
    private val snapshotDao: SnapshotDao,
    private val preferences: VaultPreferences,
    private val zipImporter: DatabaseZipImporter,
    private val backupManager: BackupManager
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
            ensureTodaySnapshotIfHasCards()
        }
        return result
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

    fun observeSealedInSet(setId: String): Flow<List<SealedProductEntity>> = sealedProductDao.observeSealedBySetId(setId)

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
        ).map { cards ->
            cards.filterNot { it.language.lowercase().startsWith("zh") }
        }
    }

    fun observeGroupedCollection(): Flow<List<GroupedCollectionCard>> {
        return collectionDao.observeCollectionWithCards().map { items ->
            buildGroupedCards(items.filterNot { it.card.language.lowercase().startsWith("zh") })
        }
    }

    fun observePortfolioSummary(): Flow<PortfolioSummary> {
        return collectionDao.observeCollectionWithCards().map { items ->
            buildPortfolioSummary(items.filterNot { it.card.language.lowercase().startsWith("zh") })
        }
    }

    fun observeChartPoints(): Flow<List<ChartPoint>> {
        return snapshotDao.observeAllSnapshots().map { list ->
            list.map { snap ->
                ChartPoint(
                    dateKey = snap.dateKey,
                    displayDate = snap.dateKey,
                    totalCardsCount = snap.totalCardsCount
                )
            }
        }
    }

    suspend fun setScannerAutoAdd(enabled: Boolean) {
        preferences.setScannerAutoAdd(enabled)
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
        quantity: Int
    ): Long {
        return withContext(Dispatchers.IO) {
            cardCatalogDao.upsertCard(card)
            val entity = CollectionItemEntity(
                cardId = card.cardId,
                variant = variant.name,
                condition = condition.name,
                quantity = quantity.coerceAtLeast(1),
                purchasePricePln = 0.0,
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
        quantity: Int
    ) {
        withContext(Dispatchers.IO) {
            val existing = collectionDao.getItemById(entryId) ?: return@withContext
            collectionDao.updateItem(
                existing.copy(
                    variant = variant.name,
                    condition = condition.name,
                    quantity = quantity.coerceAtLeast(1)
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
            val targetLanguages = resolveOcrSearchLanguages(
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
                PhysicalSetFilter.isPhysicalSet(it) &&
                    !it.language.lowercase().startsWith("zh") &&
                    it.cardLanguage() in enabledLangSet
            }
            val countMatchingSetIds = if (parsed.expectedSetCount != null && parsed.expectedSetCount > 0) {
                allSets.filter { it.officialCount == parsed.expectedSetCount }
                    .flatMap { listOf(it.effectiveApiSetId().lowercase(), it.setId.substringAfter(":").lowercase()) }
                    .filter { it.isNotEmpty() }
                    .toSet()
            } else {
                emptySet()
            }

            val localCodeMatches = if (fullVariants.isNotEmpty() || localVariants.isNotEmpty()) {
                cardCatalogDao.findByOcrCodeCandidates(
                    fullCandidates = fullVariants.ifEmpty { listOf("__none__") },
                    localCandidates = localVariants.ifEmpty { listOf("__none__") },
                    languages = targetLanguages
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
                        languages = targetLanguages
                    )
                    primaryLatinToken.length >= 4 -> cardCatalogDao.findByNameSnippetOnce(
                        nameToken = primaryLatinToken,
                        languages = targetLanguages
                    )
                    else -> emptyList()
                }
            } else {
                emptyList()
            }

            val localPool = (localCodeMatches + localNameMatches)
                .filterNot { it.language.lowercase().startsWith("zh") }
                .distinctBy { it.cardId }
            OcrCandidateScorer.evaluate(
                parsed = parsed,
                rawCandidates = localPool,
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
            val alphaDigits = ALPHA_DIGITS_REGEX.find(raw)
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
                .filterNot { it.card.language.lowercase().startsWith("zh") }
            val snapshots = snapshotDao.getAllSnapshotsOnce()
            val payload = BackupPayloadDto(
                schemaVersion = 2,
                exportedAt = System.currentTimeMillis(),
                eurPlnRate = 0.0,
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
                        trendEur = null,
                        trendHoloEur = null,
                        lowHoloEur = null,
                        variant = pair.item.variant,
                        condition = pair.item.condition,
                        quantity = pair.item.quantity,
                        purchasePricePln = 0.0,
                        addedAt = pair.item.addedAt,
                        language = pair.card.language,
                        apiCardId = pair.card.effectiveApiCardId()
                    )
                },
                snapshots = snapshots.map { s ->
                    BackupSnapshotDto(
                        dateKey = s.dateKey,
                        totalValuePln = 0.0,
                        totalValueEur = 0.0,
                        totalCostPln = 0.0,
                        eurPlnRate = 0.0,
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
            val validItems = parsed.items.filterNot { it.language.lowercase().startsWith("zh") }
            val catalogCards = validItems.map { it.toCatalogEntity() }.distinctBy { it.cardId }
            if (catalogCards.isNotEmpty()) {
                cardCatalogDao.upsertCards(catalogCards)
            }
            val collectionItems = validItems.map { it.toCollectionEntity() }
            if (collectionItems.isNotEmpty()) {
                collectionDao.insertItems(collectionItems)
            }
            val snapshots = parsed.snapshots.map { it.toEntity() }
            if (snapshots.isNotEmpty()) {
                snapshotDao.upsertSnapshots(snapshots)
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
            .filterNot { it.card.language.lowercase().startsWith("zh") }
        if (items.isEmpty() && snapshotDao.getAllSnapshotsOnce().isEmpty()) {
            return
        }
        val summary = buildPortfolioSummary(items)
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        snapshotDao.upsertSnapshot(
            PortfolioSnapshotEntity(
                dateKey = todayKey,
                totalValuePln = 0.0,
                totalValueEur = 0.0,
                totalCostPln = 0.0,
                eurPlnRate = 0.0,
                totalCardsCount = summary.totalCopies,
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

    private fun buildPortfolioSummary(
        items: List<CollectionItemWithCard>
    ): PortfolioSummary {
        var totalCopies = 0
        val rarityMap = mutableMapOf<String, Int>()
        val finishMap = mutableMapOf<CardVariant, Int>()
        val uniqueIds = mutableSetOf<String>()

        for (row in items) {
            val qty = row.item.quantity.coerceAtLeast(1)
            val variant = runCatching { CardVariant.valueOf(row.item.variant) }.getOrDefault(CardVariant.NORMAL)
            totalCopies += qty
            uniqueIds.add(row.card.cardId)

            val bucket = row.card.normalizedRarityBucket()
            rarityMap[bucket] = (rarityMap[bucket] ?: 0) + qty
            finishMap[variant] = (finishMap[variant] ?: 0) + qty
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
            totalCopies = totalCopies,
            uniqueCards = uniqueIds.size,
            rarityBreakdown = rarityBreakdown,
            finishBreakdown = finishBreakdown
        )
    }

    private companion object {
        val ALPHA_DIGITS_REGEX = Regex("""^([a-z]+)0*(\d+)$""")
    }
}

private val JA_PROMO_DENOM_REGEX = Regex("""^(?:SV|S|SM|XY|BW|DPT|DP|L|ADV|PCG|M)-P$""")

internal fun resolveOcrSearchLanguages(
    parsed: ParsedOcrFrame,
    enabledLanguages: List<CardLanguage>
): List<String> {
    val orderedEnabled = CardLanguage.entries
        .filter { it in enabledLanguages }
        .ifEmpty { listOf(CardLanguage.ENGLISH) }

    if (orderedEnabled.size == 1) {
        return orderedEnabled.first().apiLanguages
    }

    val denomUpper = parsed.rawSetDenominator?.trim()?.uppercase().orEmpty()
    val isJaPromoDenom = JA_PROMO_DENOM_REGEX.matches(denomUpper)
    val hasEn = CardLanguage.ENGLISH in orderedEnabled
    val hasJa = CardLanguage.JAPANESE in orderedEnabled
    val allEnabledApi = orderedEnabled.flatMap { it.apiLanguages }

    return when {
        (parsed.detectedTitleScript == OcrTitleScript.JAPANESE || isJaPromoDenom) && hasJa -> buildList {
            add("ja")
            if (hasEn) add("en")
        }
        (parsed.detectedTitleScript == OcrTitleScript.LATIN || parsed.detectedTitleScript == OcrTitleScript.NONE) && hasEn -> {
            listOf("en")
        }
        else -> allEnabledApi
    }
}
