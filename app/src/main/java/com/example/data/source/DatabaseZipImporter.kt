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
    val imagePath: String? = null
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
    val language: String? = null
)

@JsonClass(generateAdapter = true)
data class ZipSealedDto(
    val setCode: String = "",
    val productName: String = "",
    val imagePath: String = ""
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

class DatabaseZipImporter(
    private val moshi: Moshi,
    private val database: PokeVaultDatabase,
    private val setDao: SetDao,
    private val cardCatalogDao: CardCatalogDao,
    private val sealedProductDao: SealedProductDao
) {
    private val setInfoAdapter by lazy { moshi.adapter(SetInfoJsonDto::class.java) }
    private val dataJsonAdapter by lazy { moshi.adapter(DatabaseDataJsonDto::class.java) }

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
        private const val SET_INFO_FILE = "set_info.json"
        private const val DATA_FILE = "data.json"
        private const val DEFAULT_SET_ICON_FILE = "set_icon.webp"
        private const val IO_BUFFER_SIZE = 32 * 1024
        private const val SQLITE_BATCH_SIZE = 450
        private const val MAX_JSON_ENTRY_BYTES = 16 * 1024 * 1024

        private val NON_SLUG_REGEX = Regex("""[^a-z0-9._-]+""")
        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val NON_ALNUM_REGEX = Regex("""[^A-Za-z0-9]""")
        private val ISO_DATE_PREFIX_REGEX = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})""")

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
                val baseSetId = slugifySetId(folderLabel)
                var uniqueSetId = baseSetId
                var suffix = 2
                while (!seenSetIds.add(uniqueSetId)) {
                    uniqueSetId = "${baseSetId}_$suffix"
                    suffix++
                }

                val setName = setInfo.setName.trim().ifBlank { folderLabel }
                val cards = dataJson.cards
                val sealed = dataJson.sealed

                val primarySetCode = cards.firstNotNullOfOrNull { it.setCode.trim().takeIf(String::isNotEmpty) }
                    ?: sealed.firstNotNullOfOrNull { it.setCode.trim().takeIf(String::isNotEmpty) }
                    ?: deriveSetCodeFallback(folderLabel)

                val setLang = inferSetLanguage(
                    explicitLang = cards.firstNotNullOfOrNull { it.language?.trim()?.takeIf(String::isNotEmpty) },
                    setName = setName,
                    sampleCardNames = cards.take(8).map { it.productName }
                ) ?: return@forEachIndexed

                val iconRelInSet = sanitizeRelativeAssetPath(setInfo.imagePath) ?: DEFAULT_SET_ICON_FILE
                val iconZipPath = "${setPrefix}$iconRelInSet"
                val logoUri = if (iconZipPath in extractedRelativePaths) {
                    File(finalMediaDir, iconZipPath).toURI().toString()
                } else {
                    null
                }

                val parsedNumbers = cards.mapIndexed { idx, dto ->
                    parseCardNumber(dto.number, idx + 1)
                }
                val normalizedReleaseDate = normalizeReleaseDate(setInfo.releaseDate)

                val setEntity = SetEntity(
                    setId = uniqueSetId,
                    name = setName,
                    logoUrl = logoUri,
                    symbolUrl = null,
                    officialCount = cards.size,
                    totalCount = cards.size,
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
                            apiCardId = readableApiId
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
                            language = setLang
                        )
                    )
                }
            }

            if (parsedSets.isEmpty() || parsedCards.isEmpty()) {
                throw IllegalArgumentException(
                    "Archiwum .zip nie zawiera żadnych prawidłowych setów z kartami."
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
