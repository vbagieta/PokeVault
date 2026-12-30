package com.example.data.source

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.CardCatalogDao
import com.example.data.local.CardCatalogEntity
import com.example.data.local.PokeVaultDatabase
import com.example.data.local.SealedProductDao
import com.example.data.local.SealedProductEntity
import com.example.data.local.SetDao
import com.example.data.local.SetEntity
import com.example.domain.model.PhysicalSetFilter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

@JsonClass(generateAdapter = true)
data class SetInfoJsonDto(
    val setName: String = "",
    val releaseDate: String? = null,
    val imagePath: String? = null,
    val totalCards: Int? = null,
    val uniqueCards: Int? = null
)

@JsonClass(generateAdapter = true)
data class ZipCardDto(
    val setCode: String = "",
    val productName: String = "",
    val number: String = "",
    val rarity: String = "",
    val cardType: String = "Pokemon",
    val variants: List<String>? = null,
    val imagePath: String = "",
    val language: String? = null,
    val productId: Long? = null,
    val tcgplayerId: Long? = null
)

@JsonClass(generateAdapter = true)
data class ZipSealedDto(
    val setCode: String = "",
    val productName: String = "",
    val imagePath: String = "",
    val productId: Long? = null,
    val tcgplayerId: Long? = null
)

@JsonClass(generateAdapter = true)
data class DatabaseDataJsonDto(
    val cards: List<ZipCardDto> = emptyList(),
    val sealed: List<ZipSealedDto> = emptyList()
)

data class DatabaseImportStats(
    val setsCount: Int,
    val cardsCount: Int,
    val sealedCount: Int,
    val extractedImagesCount: Int,
    val importedAtMillis: Long
)

data class ParsedZipCatalog(
    val sets: List<SetEntity>,
    val cards: List<CardCatalogEntity>,
    val sealedProducts: List<SealedProductEntity>,
    val extractedImagesCount: Int
)

@JsonClass(generateAdapter = true)
data class ModuleManifestCountsDto(
    val sets: Int = 0,
    val cardsTotal: Int = 0,
    val cardsMapped: Int = 0,
    val sealedTotal: Int = 0,
    val sealedMapped: Int = 0
)

@JsonClass(generateAdapter = true)
data class ModuleManifestDto(
    val moduleId: String = "",
    val builtAt: String = "",
    val schemaVersion: String = "1.0.0",
    val cmCacheUpdatedAt: String? = null,
    val counts: ModuleManifestCountsDto? = null
)

@JsonClass(generateAdapter = true)
data class ModuleSetInfoDto(
    val id: String = "",
    val name: String = "",
    val era: String? = null,
    val language: String = "en",
    val code: String? = null,
    val releaseDate: String? = null,
    val imagePath: String? = null
)

@JsonClass(generateAdapter = true)
data class ModuleCardInfoDto(
    val id: String = "",
    val setId: String = "",
    val name: String = "",
    val number: String? = null,
    val rarity: String? = null,
    val printings: List<String>? = null,
    val tcgplayerId: Long? = null,
    val cardmarketId: Long? = null,
    val imagePath: String = ""
)

@JsonClass(generateAdapter = true)
data class ModuleSealedInfoDto(
    val id: String = "",
    val setId: String = "",
    val name: String = "",
    val tcgplayerId: Long? = null,
    val cardmarketId: Long? = null,
    val imagePath: String = ""
)

data class ModuleImportStats(
    val moduleId: String,
    val eraLabel: String,
    val builtAt: String,
    val schemaVersion: String,
    val setsCount: Int,
    val cardsCount: Int,
    val sealedCount: Int,
    val setIds: List<String>,
    val extractedImagesCount: Int,
    val importedAtMillis: Long
)

data class ParsedModuleCatalog(
    val moduleId: String,
    val eraLabel: String,
    val builtAt: String,
    val schemaVersion: String,
    val sets: List<SetEntity>,
    val cards: List<CardCatalogEntity>,
    val sealedProducts: List<SealedProductEntity>,
    val extractedImagesCount: Int
)

class DatabaseZipImporter(
    private val moshi: Moshi,
    private val database: PokeVaultDatabase,
    private val setDao: SetDao,
    private val cardCatalogDao: CardCatalogDao,
    private val sealedProductDao: SealedProductDao
) {
    private val setInfoAdapter by lazy { moshi.adapter(SetInfoJsonDto::class.java) }
    private val dataJsonAdapter by lazy { moshi.adapter(DatabaseDataJsonDto::class.java) }

    fun clearImportedMedia(context: Context) {
        val filesDir = context.filesDir
        File(filesDir, MEDIA_DIR_NAME).deleteRecursively()
        File(filesDir, "${MEDIA_DIR_NAME}_staging").deleteRecursively()
        File(filesDir, "${MEDIA_DIR_NAME}_backup").deleteRecursively()
    }

    suspend fun deleteModuleData(
        context: Context,
        moduleId: String,
        moduleSetIds: List<String>
    ) = withContext(Dispatchers.IO) {
        database.withTransaction {
            if (moduleSetIds.isNotEmpty()) {
                val cardIds = moduleSetIds.chunked(SQLITE_BATCH_SIZE).flatMap { chunk ->
                    cardCatalogDao.getCardIdsBySetIdsOnce(chunk)
                }
                if (cardIds.isNotEmpty()) {
                    cardIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                        cardCatalogDao.deleteUnownedCardsByIds(chunk)
                    }
                }
                val sealedIds = moduleSetIds.chunked(SQLITE_BATCH_SIZE).flatMap { chunk ->
                    sealedProductDao.getSealedIdsBySetIdsOnce(chunk)
                }
                if (sealedIds.isNotEmpty()) {
                    sealedIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                        sealedProductDao.deleteSealedByIds(chunk)
                    }
                }
                moduleSetIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                    setDao.deleteSetsByIds(chunk)
                }
            }
        }
        val safeId = sanitizeModuleDirName(moduleId)
        File(context.filesDir, "$MEDIA_DIR_NAME/$MODULES_SUBDIR/$safeId").deleteRecursively()
    }

    suspend fun importModuleFromUri(
        context: Context,
        uri: Uri,
        previousSetIdsByModuleId: Map<String, List<String>> = emptyMap()
    ): Result<ModuleImportStats> = withContext(Dispatchers.IO) {
        runCatching {
            val filesDir = context.filesDir
            val modulesRoot = File(filesDir, "$MEDIA_DIR_NAME/$MODULES_SUBDIR").apply { mkdirs() }
            val stagingDir = File(modulesRoot, "_staging_${System.currentTimeMillis()}")
            stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            val parsed = try {
                context.contentResolver.openInputStream(uri)?.use { rawStream ->
                    parseModuleArchiveStream(
                        moshi = moshi,
                        inputStream = rawStream,
                        stagingMediaDir = stagingDir,
                        modulesRootDir = modulesRoot
                    )
                } ?: throw IllegalStateException("Nie udało się otworzyć wybranego pliku modułu.")
            } catch (t: Throwable) {
                stagingDir.deleteRecursively()
                throw t
            }

            val safeModuleDirName = sanitizeModuleDirName(parsed.moduleId)
            val finalModuleDir = File(modulesRoot, safeModuleDirName)
            val backupModuleDir = File(modulesRoot, "_backup_$safeModuleDirName")

            backupModuleDir.deleteRecursively()
            if (finalModuleDir.exists()) {
                if (!finalModuleDir.renameTo(backupModuleDir)) {
                    finalModuleDir.deleteRecursively()
                }
            }
            if (!stagingDir.renameTo(finalModuleDir)) {
                stagingDir.copyRecursively(finalModuleDir, overwrite = true)
                stagingDir.deleteRecursively()
            }
            backupModuleDir.deleteRecursively()

            val otherModuleSetIds = previousSetIdsByModuleId.entries
                .filterNot { it.key.equals(parsed.moduleId, ignoreCase = true) }
                .flatMap { it.value }
                .toHashSet()
            val resolvedParsed = resolveModuleIdConflicts(parsed, otherModuleSetIds)

            val now = System.currentTimeMillis()
            val importedSetIds = resolvedParsed.sets.map { it.setId }.toHashSet()
            val importedCardIds = resolvedParsed.cards.map { it.cardId }.toHashSet()
            val importedSealedIds = resolvedParsed.sealedProducts.map { it.sealedId }.toHashSet()

            val prevSetIds = previousSetIdsByModuleId.entries
                .firstOrNull { it.key.equals(resolvedParsed.moduleId, ignoreCase = true) }
                ?.value
                .orEmpty()

            database.withTransaction {
                // Preserve existing prices & manual overrides for cards and sealed products in this module
                val existingCardsById = resolvedParsed.cards.map { it.cardId }
                    .chunked(SQLITE_BATCH_SIZE)
                    .flatMap { chunk -> cardCatalogDao.getCardsByIdsOnce(chunk) }
                    .associateBy { it.cardId }

                val existingSealedById = resolvedParsed.sealedProducts.map { it.sealedId }
                    .chunked(SQLITE_BATCH_SIZE)
                    .flatMap { chunk -> sealedProductDao.getSealedByIdsOnce(chunk) }
                    .associateBy { it.sealedId }

                val mergedCards = resolvedParsed.cards.map { fresh ->
                    val old = existingCardsById[fresh.cardId]
                    if (old != null) {
                        fresh.copy(
                            manualPricePln = old.manualPricePln,
                            trendEur = old.trendEur,
                            trendHoloEur = old.trendHoloEur,
                            avg7Eur = old.avg7Eur,
                            avgHoloEur = old.avgHoloEur,
                            lowEur = old.lowEur,
                            lowHoloEur = old.lowHoloEur,
                            cardmarketUpdated = old.cardmarketUpdated,
                            priceUpdatedAt = old.priceUpdatedAt,
                            tcgplayerProductId = fresh.tcgplayerProductId ?: old.tcgplayerProductId,
                            tcgMarketUsd = old.tcgMarketUsd,
                            tcgLowUsd = old.tcgLowUsd,
                            tcgMarketHoloUsd = old.tcgMarketHoloUsd,
                            tcgLowHoloUsd = old.tcgLowHoloUsd,
                            preferredPriceSource = old.preferredPriceSource
                        )
                    } else {
                        fresh
                    }
                }

                val mergedSealed = resolvedParsed.sealedProducts.map { fresh ->
                    val old = existingSealedById[fresh.sealedId]
                    if (old != null) {
                        fresh.copy(
                            manualPricePln = old.manualPricePln,
                            trendEur = old.trendEur,
                            avg7Eur = old.avg7Eur,
                            lowEur = old.lowEur,
                            priceUpdatedAt = old.priceUpdatedAt,
                            tcgplayerProductId = fresh.tcgplayerProductId ?: old.tcgplayerProductId,
                            tcgMarketUsd = old.tcgMarketUsd,
                            tcgLowUsd = old.tcgLowUsd,
                            preferredPriceSource = old.preferredPriceSource
                        )
                    } else {
                        fresh
                    }
                }

                // Clean up stale entries from the previous version of THIS module only
                // Never delete a setId that is owned by another module!
                if (prevSetIds.isNotEmpty()) {
                    val staleSetIds = prevSetIds.filterNot { it in importedSetIds || it in otherModuleSetIds }
                    if (staleSetIds.isNotEmpty()) {
                        staleSetIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                            setDao.deleteSetsByIds(chunk)
                        }
                    }
                    val safePrevSetIds = prevSetIds.filterNot { it in otherModuleSetIds }
                    val prevCardIds = safePrevSetIds.chunked(SQLITE_BATCH_SIZE).flatMap { chunk ->
                        cardCatalogDao.getCardIdsBySetIdsOnce(chunk)
                    }
                    val staleCardIds = prevCardIds.filterNot { it in importedCardIds }
                    if (staleCardIds.isNotEmpty()) {
                        staleCardIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                            cardCatalogDao.deleteUnownedCardsByIds(chunk)
                        }
                    }
                    val prevSealedIds = safePrevSetIds.chunked(SQLITE_BATCH_SIZE).flatMap { chunk ->
                        sealedProductDao.getSealedIdsBySetIdsOnce(chunk)
                    }
                    val staleSealedIds = prevSealedIds.filterNot { it in importedSealedIds }
                    if (staleSealedIds.isNotEmpty()) {
                        staleSealedIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                            sealedProductDao.deleteSealedByIds(chunk)
                        }
                    }
                }

                resolvedParsed.sets.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                    setDao.upsertSets(chunk)
                }
                mergedCards.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                    cardCatalogDao.upsertCards(chunk)
                }
                mergedSealed.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                    sealedProductDao.upsertSealedProducts(chunk)
                }
            }

            ModuleImportStats(
                moduleId = resolvedParsed.moduleId,
                eraLabel = resolvedParsed.eraLabel,
                builtAt = resolvedParsed.builtAt,
                schemaVersion = resolvedParsed.schemaVersion,
                setsCount = resolvedParsed.sets.size,
                cardsCount = resolvedParsed.cards.size,
                sealedCount = resolvedParsed.sealedProducts.size,
                setIds = resolvedParsed.sets.map { it.setId },
                extractedImagesCount = resolvedParsed.extractedImagesCount,
                importedAtMillis = now
            )
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<DatabaseImportStats> =
        withContext(Dispatchers.IO) {
            runCatching {
                val filesDir = context.filesDir
                val finalMediaDir = File(filesDir, MEDIA_DIR_NAME)
                val stagingMediaDir = File(filesDir, "${MEDIA_DIR_NAME}_staging")
                val backupMediaDir = File(filesDir, "${MEDIA_DIR_NAME}_backup")

                stagingMediaDir.deleteRecursively()
                stagingMediaDir.mkdirs()

                val parsed = try {
                    context.contentResolver.openInputStream(uri)?.use { rawStream ->
                        parseArchiveStream(
                            moshi = moshi,
                            inputStream = rawStream,
                            stagingMediaDir = stagingMediaDir,
                            finalMediaDir = finalMediaDir,
                            setInfoAdapter = setInfoAdapter,
                            dataJsonAdapter = dataJsonAdapter
                        )
                    } ?: throw IllegalStateException("Nie udało się otworzyć wybranego pliku .zip.")
                } catch (t: Throwable) {
                    stagingMediaDir.deleteRecursively()
                    throw t
                }

                // Atomically swap staging media directory into permanent catalog_media
                backupMediaDir.deleteRecursively()
                if (finalMediaDir.exists()) {
                    if (!finalMediaDir.renameTo(backupMediaDir)) {
                        finalMediaDir.deleteRecursively()
                    }
                }
                if (!stagingMediaDir.renameTo(finalMediaDir)) {
                    stagingMediaDir.copyRecursively(finalMediaDir, overwrite = true)
                    stagingMediaDir.deleteRecursively()
                }
                backupMediaDir.deleteRecursively()

                val now = System.currentTimeMillis()
                val importedSetIds = parsed.sets.map { it.setId }.toHashSet()
                val importedCardIds = parsed.cards.map { it.cardId }.toHashSet()
                val importedSealedIds = parsed.sealedProducts.map { it.sealedId }.toHashSet()

                database.withTransaction {
                    val existingSetIds = setDao.getAllSetIdsOnce()
                    val staleSetIds = existingSetIds.filterNot { it in importedSetIds }
                    if (staleSetIds.isNotEmpty()) {
                        staleSetIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                            setDao.deleteSetsByIds(chunk)
                        }
                    }

                    val existingCardIds = cardCatalogDao.getAllCardIdsOnce()
                    val staleCardIds = existingCardIds.filterNot { it in importedCardIds }
                    if (staleCardIds.isNotEmpty()) {
                        staleCardIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                            cardCatalogDao.deleteUnownedCardsByIds(chunk)
                        }
                    }

                    val existingSealedIds = sealedProductDao.getAllSealedIdsOnce()
                    val staleSealedIds = existingSealedIds.filterNot { it in importedSealedIds }
                    if (staleSealedIds.isNotEmpty()) {
                        staleSealedIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                            sealedProductDao.deleteSealedByIds(chunk)
                        }
                    }

                    parsed.sets.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                        setDao.upsertSets(chunk)
                    }
                    parsed.cards.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                        cardCatalogDao.upsertCards(chunk)
                    }
                    parsed.sealedProducts.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
                        sealedProductDao.upsertSealedProducts(chunk)
                    }
                }

                DatabaseImportStats(
                    setsCount = parsed.sets.size,
                    cardsCount = parsed.cards.size,
                    sealedCount = parsed.sealedProducts.size,
                    extractedImagesCount = parsed.extractedImagesCount,
                    importedAtMillis = now
                )
            }
        }

    internal data class ParsedNumberParts(
        val localId: String,
        val setCardCount: Int,
        val displayNumber: String
    )

    internal data class ParsedVariants(
        val hasNormal: Boolean,
        val hasHolo: Boolean,
        val hasReverse: Boolean,
        val hasFirstEdition: Boolean
    )

    companion object {
        private const val MEDIA_DIR_NAME = "catalog_media"
        private const val MODULES_SUBDIR = "modules"
        private const val MANIFEST_FILE = "manifest.json"
        private const val SET_INFO_FILE = "set_info.json"
        private const val CARD_INFO_FILE = "card_info.json"
        private const val SEALED_INFO_FILE = "sealed_info.json"
        private const val DATA_FILE = "data.json"
        private const val DEFAULT_SET_ICON_FILE = "set_icon.webp"
        private const val IO_BUFFER_SIZE = 32 * 1024
        private const val SQLITE_BATCH_SIZE = 450
        private const val MAX_JSON_ENTRY_BYTES = 32 * 1024 * 1024

        private val NON_SLUG_REGEX = Regex("""[^a-z0-9._-]+""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val NON_ALNUM_REGEX = Regex("""[^A-Za-z0-9]""")
        private val ISO_DATE_PREFIX_REGEX = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})""")

        internal fun sanitizeModuleDirName(moduleId: String): String {
            return moduleId.trim()
                .lowercase()
                .replace(NON_SLUG_REGEX, "_")
                .trim('_')
                .ifEmpty { "module" }
        }

        /**
         * Resolves primary-key collisions when two different modules define the same setId
         * (e.g. SV.zip -> SV10 Destined Rivals vs SV_JP.zip -> SV10 The Glory of Team Rocket).
         * Keeps the display set code (apiSetId) untouched while scoping conflicting IDs by moduleId.
         */
        internal fun resolveModuleIdConflicts(
            parsed: ParsedModuleCatalog,
            otherModuleSetIds: Set<String>
        ): ParsedModuleCatalog {
            val moduleTag = sanitizeModuleDirName(parsed.moduleId).uppercase()
            val setIdRemap = HashMap<String, String>()
            val occupied = HashSet<String>(otherModuleSetIds)

            val resolvedSets = parsed.sets.map { set ->
                val isNonEnglish = !set.language.equals("en", ignoreCase = true)
                val needsNamespace = (isNonEnglish && !set.setId.startsWith("${moduleTag}_", ignoreCase = true)) ||
                    set.setId in occupied
                if (needsNamespace) {
                    var candidate = "${moduleTag}_${set.setId}"
                    var suffix = 2
                    while (candidate in occupied) {
                        candidate = "${moduleTag}_${set.setId}_$suffix"
                        suffix++
                    }
                    setIdRemap[set.setId] = candidate
                    occupied.add(candidate)
                    set.copy(setId = candidate)
                } else {
                    occupied.add(set.setId)
                    set
                }
            }

            if (setIdRemap.isEmpty()) return parsed

            val resolvedCards = parsed.cards.map { card ->
                val newSetId = setIdRemap[card.setId] ?: return@map card
                card.copy(
                    cardId = "${newSetId}__${card.cardId}",
                    setId = newSetId,
                    apiCardId = card.apiCardId.ifEmpty { card.cardId }
                )
            }

            val resolvedSealed = parsed.sealedProducts.map { sealed ->
                val newSetId = setIdRemap[sealed.setId] ?: return@map sealed
                sealed.copy(
                    sealedId = "${newSetId}__${sealed.sealedId}",
                    setId = newSetId
                )
            }

            return parsed.copy(
                sets = resolvedSets,
                cards = resolvedCards,
                sealedProducts = resolvedSealed
            )
        }

        internal fun parseModuleArchiveStream(
            moshi: Moshi,
            inputStream: InputStream,
            stagingMediaDir: File,
            modulesRootDir: File
        ): ParsedModuleCatalog {
            val jsonEntries = HashMap<String, ByteArray>()
            val extractedRelativePaths = HashSet<String>()
            val buffer = ByteArray(IO_BUFFER_SIZE)
            val stagingCanonical = stagingMediaDir.canonicalFile
            val stagingCanonicalPath = stagingCanonical.path.trimEnd(File.separatorChar) + File.separatorChar

            ZipInputStream(BufferedInputStream(inputStream, IO_BUFFER_SIZE)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val normalizedPath = sanitizeZipEntryPath(entry.name)
                    if (!entry.isDirectory && normalizedPath != null && !shouldSkipZipEntry(normalizedPath)) {
                        val fileName = normalizedPath.substringAfterLast('/')
                        when {
                            fileName == MANIFEST_FILE ||
                                fileName == SET_INFO_FILE ||
                                fileName == CARD_INFO_FILE ||
                                fileName == SEALED_INFO_FILE -> {
                                jsonEntries[normalizedPath] = readBytesBounded(zis, buffer, MAX_JSON_ENTRY_BYTES)
                            }
                            isExtractableMediaPath(normalizedPath) -> {
                                val targetFile = File(stagingCanonical, normalizedPath).canonicalFile
                                if (!targetFile.path.startsWith(stagingCanonicalPath)) {
                                    throw SecurityException("Nieprawidłowa ścieżka w archiwum ZIP: ${entry.name}")
                                }
                                targetFile.parentFile?.mkdirs()
                                FileOutputStream(targetFile).use { out ->
                                    var read = zis.read(buffer)
                                    while (read != -1) {
                                        out.write(buffer, 0, read)
                                        read = zis.read(buffer)
                                    }
                                }
                                extractedRelativePaths.add(normalizedPath)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val manifestKey = jsonEntries.keys.firstOrNull { it == MANIFEST_FILE || it.endsWith("/$MANIFEST_FILE") }
                ?: throw IllegalArgumentException("Nie znaleziono pliku manifest.json w archiwum modułu.")
            val rootPrefix = manifestKey.substringBeforeLast('/', missingDelimiterValue = "")
            fun resolveRootKey(fileName: String): String =
                if (rootPrefix.isEmpty()) fileName else "$rootPrefix/$fileName"

            val manifestBytes = jsonEntries[manifestKey]!!
            val manifestAdapter = moshi.adapter(ModuleManifestDto::class.java)
            val manifest = manifestAdapter.fromJson(manifestBytes.toString(Charsets.UTF_8))
                ?: throw IllegalArgumentException("Nieprawidłowy plik manifest.json.")
            val moduleId = manifest.moduleId.trim()
            if (moduleId.isEmpty()) {
                throw IllegalArgumentException("Brak pola moduleId w manifest.json.")
            }

            val setInfoBytes = jsonEntries[resolveRootKey(SET_INFO_FILE)]
                ?: throw IllegalArgumentException("Nie znaleziono pliku set_info.json w module $moduleId.")
            val cardInfoBytes = jsonEntries[resolveRootKey(CARD_INFO_FILE)]
                ?: throw IllegalArgumentException("Nie znaleziono pliku card_info.json w module $moduleId.")
            val sealedInfoBytes = jsonEntries[resolveRootKey(SEALED_INFO_FILE)]

            val setListAdapter = moshi.adapter<List<ModuleSetInfoDto>>(
                Types.newParameterizedType(List::class.java, ModuleSetInfoDto::class.java)
            )
            val cardListAdapter = moshi.adapter<List<ModuleCardInfoDto>>(
                Types.newParameterizedType(List::class.java, ModuleCardInfoDto::class.java)
            )
            val sealedListAdapter = moshi.adapter<List<ModuleSealedInfoDto>>(
                Types.newParameterizedType(List::class.java, ModuleSealedInfoDto::class.java)
            )

            val rawSets = setListAdapter.fromJson(setInfoBytes.toString(Charsets.UTF_8)).orEmpty()
            val rawCards = cardListAdapter.fromJson(cardInfoBytes.toString(Charsets.UTF_8)).orEmpty()
            val rawSealed = sealedInfoBytes?.let { bytes ->
                sealedListAdapter.fromJson(bytes.toString(Charsets.UTF_8)).orEmpty()
            }.orEmpty()

            val finalModuleDir = File(modulesRootDir, sanitizeModuleDirName(moduleId))
            val now = System.currentTimeMillis()

            // Filter out Chinese sets (app supports EN and JP)
            val activeRawSets = rawSets.filter { dto ->
                val lang = dto.language.trim().lowercase()
                dto.id.isNotBlank() && !lang.startsWith("zh") && lang != "cn" && lang != "chinese"
            }

            fun resolveImageFile(rawImagePath: String): String? {
                val clean = sanitizeZipEntryPath(rawImagePath) ?: return null
                val fullRel = if (rootPrefix.isEmpty()) clean else "$rootPrefix/$clean"
                return when {
                    fullRel in extractedRelativePaths -> File(finalModuleDir, fullRel).absolutePath
                    clean in extractedRelativePaths -> File(finalModuleDir, clean).absolutePath
                    else -> null
                }
            }

            val cardsBySetId = rawCards.groupBy { it.setId.trim() }
            val setsById = LinkedHashMap<String, SetEntity>(activeRawSets.size)
            val setCodeById = HashMap<String, String>(activeRawSets.size)
            val eraCounts = LinkedHashMap<String, Int>()

            for (setDto in activeRawSets) {
                val setId = setDto.id.trim()
                val rawLang = setDto.language.trim().lowercase()
                val normalizedLang = if (rawLang == "jp" || rawLang == "ja" || rawLang == "japanese") "ja" else "en"
                val setName = setDto.name.trim().ifEmpty { setId }
                val apiSetId = setDto.code?.trim()?.ifEmpty { null } ?: setId
                val releaseDate = normalizeReleaseDate(setDto.releaseDate)
                val setLogoUrl = setDto.imagePath?.let { resolveImageFile(it) }
                val setCards = cardsBySetId[setId].orEmpty()
                val totalCount = setCards.size
                val uniqueCount = setCards
                    .mapNotNull { it.number?.trim()?.ifEmpty { null } }
                    .distinct()
                    .size
                    .takeIf { it > 0 } ?: totalCount

                val era = setDto.era?.trim().orEmpty()
                if (era.isNotEmpty()) {
                    eraCounts[era] = (eraCounts[era] ?: 0) + 1
                }

                setCodeById[setId] = apiSetId
                setsById[setId] = SetEntity(
                    setId = setId,
                    name = setName,
                    logoUrl = setLogoUrl,
                    symbolUrl = null,
                    officialCount = uniqueCount,
                    totalCount = totalCount,
                    releaseDate = releaseDate,
                    cardsSynced = true,
                    updatedAt = now,
                    language = normalizedLang,
                    apiSetId = apiSetId
                )
            }

            val eraLabel = eraCounts.maxByOrNull { it.value }?.key ?: moduleId

            val parsedCards = ArrayList<CardCatalogEntity>(rawCards.size)
            val seenCardIds = HashSet<String>(rawCards.size)
            for (cardDto in rawCards) {
                val cardId = cardDto.id.trim()
                val setId = cardDto.setId.trim()
                if (cardId.isEmpty() || !seenCardIds.add(cardId)) continue
                val setEntity = setsById[setId] ?: continue

                val rawNumber = cardDto.number?.trim().orEmpty()
                val numberParts = if (rawNumber.isNotEmpty()) {
                    parseCardNumber(rawNumber, setEntity.officialCount)
                } else {
                    val fallbackLocal = cardId.substringAfterLast('-').ifEmpty { cardId }
                    ParsedNumberParts(
                        localId = fallbackLocal,
                        setCardCount = 0,
                        displayNumber = fallbackLocal
                    )
                }

                val cardRarity = cardDto.rarity?.trim().orEmpty()
                val variants = resolveCardVariants(
                    explicitVariants = cardDto.printings,
                    rarity = cardRarity,
                    cardType = ""
                )

                parsedCards.add(
                    CardCatalogEntity(
                        cardId = cardId,
                        setId = setId,
                        setName = setEntity.name,
                        localId = numberParts.localId,
                        setCardCount = numberParts.setCardCount,
                        displayNumber = numberParts.displayNumber,
                        name = cardDto.name.trim().ifEmpty { cardId },
                        rarity = cardRarity,
                        category = "Pokemon",
                        imageUrl = resolveImageFile(cardDto.imagePath),
                        hasNormal = variants.hasNormal,
                        hasHolo = variants.hasHolo,
                        hasReverse = variants.hasReverse,
                        hasFirstEdition = variants.hasFirstEdition,
                        language = setEntity.language,
                        apiCardId = cardId,
                        cardmarketProductId = cardDto.cardmarketId?.takeIf { it > 0L },
                        tcgplayerProductId = cardDto.tcgplayerId?.takeIf { it > 0L }
                    )
                )
            }

            val parsedSealed = ArrayList<SealedProductEntity>(rawSealed.size)
            val seenSealedIds = HashSet<String>(rawSealed.size)
            for (sealedDto in rawSealed) {
                val sealedId = sealedDto.id.trim()
                val setId = sealedDto.setId.trim()
                if (sealedId.isEmpty() || !seenSealedIds.add(sealedId)) continue
                val setEntity = setsById[setId] ?: continue

                parsedSealed.add(
                    SealedProductEntity(
                        sealedId = sealedId,
                        setId = setId,
                        setName = setEntity.name,
                        setCode = setCodeById[setId] ?: setId,
                        name = sealedDto.name.trim().ifEmpty { sealedId },
                        imageUrl = resolveImageFile(sealedDto.imagePath),
                        language = setEntity.language,
                        cardmarketProductId = sealedDto.cardmarketId?.takeIf { it > 0L },
                        tcgplayerProductId = sealedDto.tcgplayerId?.takeIf { it > 0L }
                    )
                )
            }

            if (setsById.isEmpty()) {
                throw IllegalArgumentException("Moduł $moduleId nie zawiera żadnych obsługiwanych setów.")
            }

            return ParsedModuleCatalog(
                moduleId = moduleId,
                eraLabel = eraLabel,
                builtAt = manifest.builtAt,
                schemaVersion = manifest.schemaVersion,
                sets = setsById.values.toList(),
                cards = parsedCards,
                sealedProducts = parsedSealed,
                extractedImagesCount = extractedRelativePaths.size
            )
        }

        internal fun parseArchiveStream(
            moshi: Moshi,
            inputStream: InputStream,
            stagingMediaDir: File,
            finalMediaDir: File,
            setInfoAdapter: com.squareup.moshi.JsonAdapter<SetInfoJsonDto> = moshi.adapter(SetInfoJsonDto::class.java),
            dataJsonAdapter: com.squareup.moshi.JsonAdapter<DatabaseDataJsonDto> = moshi.adapter(DatabaseDataJsonDto::class.java)
        ): ParsedZipCatalog {
            val jsonEntries = HashMap<String, ByteArray>()
            val extractedRelativePaths = HashSet<String>()
            val buffer = ByteArray(IO_BUFFER_SIZE)
            val stagingCanonical = stagingMediaDir.canonicalFile
            val stagingCanonicalPath = stagingCanonical.path.trimEnd(File.separatorChar) + File.separatorChar

            ZipInputStream(BufferedInputStream(inputStream, IO_BUFFER_SIZE)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val normalizedPath = sanitizeZipEntryPath(entry.name)
                    if (!entry.isDirectory && normalizedPath != null && !shouldSkipZipEntry(normalizedPath)) {
                        val fileName = normalizedPath.substringAfterLast('/')
                        when {
                            fileName == SET_INFO_FILE || fileName == DATA_FILE -> {
                                jsonEntries[normalizedPath] = readBytesBounded(zis, buffer, MAX_JSON_ENTRY_BYTES)
                            }
                            isExtractableMediaPath(normalizedPath) -> {
                                val targetFile = File(stagingCanonical, normalizedPath).canonicalFile
                                if (!targetFile.path.startsWith(stagingCanonicalPath)) {
                                    throw SecurityException("Nieprawidłowa ścieżka w archiwum ZIP: ${entry.name}")
                                }
                                targetFile.parentFile?.mkdirs()
                                FileOutputStream(targetFile).use { out ->
                                    var read = zis.read(buffer)
                                    while (read != -1) {
                                        out.write(buffer, 0, read)
                                        read = zis.read(buffer)
                                    }
                                }
                                extractedRelativePaths.add(normalizedPath)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val setInfoPaths = jsonEntries.keys
                .filter { it == SET_INFO_FILE || it.endsWith("/$SET_INFO_FILE") }
                .sorted()

            if (setInfoPaths.isEmpty()) {
                throw IllegalArgumentException(
                    "Nie znaleziono plików $SET_INFO_FILE w archiwum .zip. Sprawdź strukturę pliku database.zip."
                )
            }

            val now = System.currentTimeMillis()
            val parsedSets = ArrayList<SetEntity>(setInfoPaths.size)
            val parsedCards = ArrayList<CardCatalogEntity>(setInfoPaths.size * 64)
            val parsedSealed = ArrayList<SealedProductEntity>(setInfoPaths.size * 16)
            val seenSetIds = HashSet<String>()

            setInfoPaths.forEachIndexed { setIndex, infoPath ->
                val setPrefix = infoPath.removeSuffix(SET_INFO_FILE)
                val dataPath = "${setPrefix}$DATA_FILE"
                val infoBytes = jsonEntries[infoPath] ?: return@forEachIndexed
                val dataBytes = jsonEntries[dataPath]
                    ?: throw IllegalArgumentException(
                        "Brak pliku $DATA_FILE dla setu \"${setPrefix.trimEnd('/').ifEmpty { "root" }}\"."
                    )

                val setInfo = setInfoAdapter.fromJson(infoBytes.toString(Charsets.UTF_8))
                    ?: throw IllegalArgumentException("Nieprawidłowy format JSON w pliku $infoPath.")
                val dataJson = dataJsonAdapter.fromJson(dataBytes.toString(Charsets.UTF_8))
                    ?: throw IllegalArgumentException("Nieprawidłowy format JSON w pliku $dataPath.")

                val folderLabel = setPrefix.trimEnd('/').substringAfterLast('/').ifBlank {
                    setInfo.setName.ifBlank { "set_${setIndex + 1}" }
                }
                val setName = setInfo.setName.trim().ifBlank { folderLabel }
                val cards = dataJson.cards
                val sealed = dataJson.sealed

                val pathLang = inferLanguageFromZipPath(setPrefix)
                val setLang = inferSetLanguage(
                    explicitLang = pathLang
                        ?: cards.firstNotNullOfOrNull { it.language?.trim()?.takeIf(String::isNotEmpty) },
                    setName = setName,
                    sampleCardNames = if (cards.isNotEmpty()) {
                        cards.take(8).map { it.productName }
                    } else {
                        sealed.take(8).map { it.productName }
                    }
                ) ?: return@forEachIndexed

                val rawBaseSetId = slugifySetId(folderLabel)
                val baseSetId = if (setLang == "ja" && !rawBaseSetId.startsWith("ja_")) {
                    "ja_$rawBaseSetId"
                } else {
                    rawBaseSetId
                }
                var uniqueSetId = baseSetId
                var suffix = 2
                while (!seenSetIds.add(uniqueSetId)) {
                    uniqueSetId = "${baseSetId}_$suffix"
                    suffix++
                }

                val primarySetCode = cards.firstNotNullOfOrNull { it.setCode.trim().takeIf(String::isNotEmpty) }
                    ?: sealed.firstNotNullOfOrNull { it.setCode.trim().takeIf(String::isNotEmpty) }
                    ?: deriveSetCodeFallback(folderLabel)

                val rawIconRel = sanitizeRelativeAssetPath(setInfo.imagePath)
                val iconInSameFolder = rawIconRel?.takeIf { !it.contains('/') } ?: DEFAULT_SET_ICON_FILE
                val iconZipPath = "${setPrefix}$iconInSameFolder"
                val logoUri = if (iconZipPath in extractedRelativePaths) {
                    File(finalMediaDir, iconZipPath).toURI().toString()
                } else {
                    null
                }

                val parsedNumbers = cards.mapIndexed { idx, dto ->
                    parseCardNumber(dto.number, idx + 1)
                }
                val normalizedReleaseDate = normalizeReleaseDate(setInfo.releaseDate)

                val computedUniqueCount = parsedNumbers
                    .map { num ->
                        val disp = num.displayNumber.trim()
                        if (disp.isNotEmpty() && disp != "—") disp.lowercase() else num.localId.trim().lowercase()
                    }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .size
                val resolvedTotalCount = (setInfo.totalCards?.takeIf { it > 0 }) ?: cards.size
                val resolvedUniqueCount = (setInfo.uniqueCards?.takeIf { it > 0 }) ?: computedUniqueCount

                val setEntity = SetEntity(
                    setId = uniqueSetId,
                    name = setName,
                    logoUrl = logoUri,
                    symbolUrl = null,
                    officialCount = resolvedUniqueCount,
                    totalCount = resolvedTotalCount,
                    releaseDate = normalizedReleaseDate,
                    cardsSynced = true,
                    updatedAt = now,
                    language = setLang,
                    apiSetId = primarySetCode.uppercase()
                )
                if (!PhysicalSetFilter.isPhysicalSet(setEntity)) {
                    return@forEachIndexed
                }
                parsedSets.add(setEntity)

                val seenCardIds = HashSet<String>(cards.size)
                cards.forEachIndexed { idx, dto ->
                    val rawExplicitLang = dto.language?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
                    if (rawExplicitLang != null && rawExplicitLang.startsWith("zh")) {
                        return@forEachIndexed
                    }
                    val cardLanguage = if (rawExplicitLang == "ja") "ja" else setLang
                    val num = parsedNumbers[idx]
                    val cardName = dto.productName.trim().ifBlank { "Karta #${idx + 1}" }
                    val cardSetCode = dto.setCode.trim().ifBlank { primarySetCode }.uppercase()
                    val rarity = dto.rarity.trim().ifBlank { "Unknown" }
                    val category = dto.cardType.trim().ifBlank { "Pokemon" }
                    val cardRelPath = sanitizeRelativeAssetPath(dto.imagePath)
                    val cardZipPath = cardRelPath?.let { "${setPrefix}$it" }
                    val imageUri = if (cardZipPath != null && cardZipPath in extractedRelativePaths) {
                        File(finalMediaDir, cardZipPath).toURI().toString()
                    } else {
                        null
                    }

                    val baseCardKey = cardRelPath?.takeIf { it.isNotBlank() }
                        ?: "${num.localId}|${cardName.lowercase()}|$idx"
                    var cardId = "$uniqueSetId|$baseCardKey"
                    var dupSuffix = 2
                    while (!seenCardIds.add(cardId)) {
                        cardId = "$uniqueSetId|$baseCardKey#$dupSuffix"
                        dupSuffix++
                    }

                    val readableApiId = buildString {
                        if (cardSetCode.isNotEmpty()) {
                            append(cardSetCode)
                            append('-')
                        }
                        append(num.localId.ifBlank { (idx + 1).toString() })
                    }

                    val variants = resolveCardVariants(
                        explicitVariants = dto.variants,
                        rarity = rarity,
                        cardType = category
                    )

                    parsedCards.add(
                        CardCatalogEntity(
                            cardId = cardId,
                            setId = uniqueSetId,
                            setName = setName,
                            localId = num.localId,
                            setCardCount = if (num.setCardCount > 0) num.setCardCount else 0,
                            displayNumber = num.displayNumber,
                            name = cardName,
                            rarity = rarity,
                            category = category,
                            imageUrl = imageUri,
                            hasNormal = variants.hasNormal,
                            hasHolo = variants.hasHolo,
                            hasReverse = variants.hasReverse,
                            hasFirstEdition = variants.hasFirstEdition,
                            trendEur = null,
                            trendHoloEur = null,
                            avg7Eur = null,
                            lowEur = null,
                            lowHoloEur = null,
                            cardmarketUpdated = null,
                            priceUpdatedAt = 0L,
                            language = cardLanguage,
                            apiCardId = readableApiId,
                            cardmarketProductId = dto.productId?.takeIf { it > 0L }
                        )
                    )
                }

                val seenSealedIds = HashSet<String>(sealed.size)
                sealed.forEachIndexed { idx, dto ->
                    val sealedName = dto.productName.trim().ifBlank { "Produkt Sealed #${idx + 1}" }
                    val sealedSetCode = dto.setCode.trim().ifBlank { primarySetCode }.uppercase()
                    val sealedRelPath = sanitizeRelativeAssetPath(dto.imagePath)
                    val sealedZipPath = sealedRelPath?.let { "${setPrefix}$it" }
                    val imageUri = if (sealedZipPath != null && sealedZipPath in extractedRelativePaths) {
                        File(finalMediaDir, sealedZipPath).toURI().toString()
                    } else {
                        null
                    }
                    val baseSealedKey = sealedRelPath?.takeIf { it.isNotBlank() }
                        ?: "${sealedName.lowercase()}|$idx"
                    var sealedId = "$uniqueSetId|sealed|$baseSealedKey"
                    var dupSuffix = 2
                    while (!seenSealedIds.add(sealedId)) {
                        sealedId = "$uniqueSetId|sealed|$baseSealedKey#$dupSuffix"
                        dupSuffix++
                    }
                    parsedSealed.add(
                        SealedProductEntity(
                            sealedId = sealedId,
                            setId = uniqueSetId,
                            setName = setName,
                            setCode = sealedSetCode,
                            name = sealedName,
                            imageUrl = imageUri,
                            language = setLang,
                            cardmarketProductId = dto.productId?.takeIf { it > 0L }
                        )
                    )
                }
            }

            if (parsedSets.isEmpty() || (parsedCards.isEmpty() && parsedSealed.isEmpty())) {
                throw IllegalArgumentException(
                    "Archiwum .zip nie zawiera żadnych prawidłowych setów z kartami ani produktami Sealed."
                )
            }

            return ParsedZipCatalog(
                sets = parsedSets,
                cards = parsedCards,
                sealedProducts = parsedSealed,
                extractedImagesCount = extractedRelativePaths.size
            )
        }

        internal fun normalizeReleaseDate(rawDate: String?): String {
            val clean = rawDate?.trim().orEmpty()
            if (clean.isEmpty()) return ""
            val match = ISO_DATE_PREFIX_REGEX.find(clean) ?: return clean
            val year = match.groupValues[1]
            val month = match.groupValues[2].padStart(2, '0')
            val day = match.groupValues[3].padStart(2, '0')
            return "$year-$month-$day"
        }

        internal fun resolveCardVariants(
            explicitVariants: List<String>?,
            rarity: String,
            cardType: String
        ): ParsedVariants {
            val cleaned = explicitVariants
                ?.map { it.trim().lowercase() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()

            if (cleaned.isNotEmpty()) {
                var hasNormal = false
                var hasHolo = false
                var hasReverse = false
                var hasFirstEdition = false
                for (token in cleaned) {
                    when {
                        token == "normal" || token == "standard" -> hasNormal = true
                        token.contains("reverse") -> hasReverse = true
                        token.contains("1st") || token.contains("first") -> hasFirstEdition = true
                        token.contains("holo") || token.contains("foil") || token.contains("stamped") || token.contains("promo") -> {
                            hasHolo = true
                        }
                        else -> hasNormal = true
                    }
                }
                if (!hasNormal && !hasHolo && !hasReverse && !hasFirstEdition) {
                    hasNormal = true
                }
                return ParsedVariants(
                    hasNormal = hasNormal,
                    hasHolo = hasHolo,
                    hasReverse = hasReverse,
                    hasFirstEdition = hasFirstEdition
                )
            }

            val inferred = inferVariants(rarity = rarity, cardType = cardType)
            return ParsedVariants(
                hasNormal = inferred.first,
                hasHolo = inferred.second,
                hasReverse = inferred.third,
                hasFirstEdition = false
            )
        }

        internal fun parseCardNumber(rawNumber: String, fallbackIndex: Int): ParsedNumberParts {
            val clean = rawNumber.trim().removePrefix("#").trim()
            if (clean.isEmpty()) {
                return ParsedNumberParts(
                    localId = fallbackIndex.toString().padStart(3, '0'),
                    setCardCount = 0,
                    displayNumber = "—"
                )
            }
            val slashIdx = clean.indexOf('/')
            if (slashIdx in 1 until clean.lastIndex) {
                val left = clean.substring(0, slashIdx).trim()
                val right = clean.substring(slashIdx + 1).trim()
                val denomInt = right.toIntOrNull() ?: 0
                return ParsedNumberParts(
                    localId = left,
                    setCardCount = denomInt,
                    displayNumber = "$left/$right"
                )
            }
            return ParsedNumberParts(
                localId = clean,
                setCardCount = 0,
                displayNumber = clean
            )
        }

        private fun inferVariants(rarity: String, cardType: String): Triple<Boolean, Boolean, Boolean> {
            val r = rarity.trim().lowercase()
            val t = cardType.trim().lowercase()
            if (t == "energy" && (r.isEmpty() || r == "common" || r == "basic energy" || r == "unknown")) {
                return Triple(true, false, false)
            }
            return when {
                r.contains("special illustration") ||
                    r.contains("illustration rare") ||
                    r.contains("hyper") ||
                    r.contains("secret") ||
                    r.contains("ultra") ||
                    r.contains("double rare") ||
                    r.contains("shiny") ||
                    r.contains("radiant") ||
                    r.contains("amazing") ||
                    r.contains("ace spec") ||
                    r.contains("full art") ||
                    r.contains("classic") ||
                    r.contains("promo") ||
                    r.contains("vmax") ||
                    r.contains("vstar") -> Triple(false, true, false)

                r.contains("holo") -> Triple(false, true, true)
                r == "common" || r == "uncommon" || r == "rare" -> Triple(true, false, true)
                else -> Triple(true, false, false)
            }
        }

        /**
         * Returns "en", "ja", or null if the set is Chinese (skipped).
         */
        internal fun inferLanguageFromZipPath(setPrefix: String): String? {
            val segments = setPrefix
                .replace('\\', '/')
                .split('/')
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
            for (segment in segments) {
                when (segment) {
                    "japanese", "ja", "jp", "jpn" -> return "ja"
                    "english", "en", "eng" -> return "en"
                }
            }
            return null
        }

        private fun inferSetLanguage(
            explicitLang: String?,
            setName: String,
            sampleCardNames: List<String>
        ): String? {
            if (!explicitLang.isNullOrBlank()) {
                val lower = explicitLang.lowercase()
                if (lower.startsWith("zh")) return null
                return if (lower == "ja") "ja" else "en"
            }
            val combined = buildString {
                append(setName)
                sampleCardNames.forEach {
                    append(' ')
                    append(it)
                }
            }
            var hasKana = false
            var hasHan = false
            for (ch in combined) {
                when {
                    ch in '\u3040'..'\u309F' || ch in '\u30A0'..'\u30FF' || ch in '\uFF65'..'\uFF9F' -> hasKana = true
                    ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF' -> hasHan = true
                }
            }
            return when {
                hasKana -> "ja"
                hasHan -> null
                else -> "en"
            }
        }

        private fun sanitizeZipEntryPath(rawName: String): String? {
            val unified = rawName.replace('\\', '/').trim().trimStart('/')
            if (unified.isEmpty()) return null
            val segments = unified.split('/')
            if (segments.any { it == ".." || it == "." || it.isEmpty() }) return null
            return segments.joinToString("/")
        }

        private fun sanitizeRelativeAssetPath(rawPath: String?): String? {
            val clean = rawPath?.replace('\\', '/')?.trim()?.trimStart('/') ?: return null
            if (clean.isEmpty()) return null
            val segments = clean.split('/')
            if (segments.any { it == ".." || it == "." || it.isEmpty() }) return null
            return segments.joinToString("/")
        }

        private fun shouldSkipZipEntry(path: String): Boolean {
            return path.startsWith("__MACOSX/") || path.contains("/._") || path.startsWith("._")
        }

        private fun isExtractableMediaPath(path: String): Boolean {
            val lower = path.lowercase()
            return lower.endsWith(".webp") || lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
        }

        private fun readBytesBounded(zis: ZipInputStream, buffer: ByteArray, maxBytes: Int): ByteArray {
            val baos = ByteArrayOutputStream(4096)
            var total = 0
            var read = zis.read(buffer)
            while (read != -1) {
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("Plik JSON w archiwum przekracza dozwolony rozmiar.")
                }
                baos.write(buffer, 0, read)
                read = zis.read(buffer)
            }
            return baos.toByteArray()
        }

        private fun slugifySetId(rawFolder: String): String {
            val slug = rawFolder.trim().lowercase()
                .replace(NON_SLUG_REGEX, "-")
                .trim('-')
            return slug.ifEmpty { "imported_set" }
        }

        private fun deriveSetCodeFallback(folderLabel: String): String {
            val firstToken = folderLabel.trim()
                .split(WHITESPACE_REGEX)
                .firstOrNull()
                ?.replace(NON_ALNUM_REGEX, "")
                .orEmpty()
            return firstToken.take(6).ifEmpty { "SET" }.uppercase()
        }
    }
}
