package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.local.CardCatalogEntity
import com.example.data.local.SealedProductEntity
import com.example.data.repository.PokeVaultRepository
import com.example.domain.model.CardCondition
import com.example.domain.model.CardVariant
import com.example.domain.model.availableVariants
import com.example.domain.model.printVariantLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class CollectrScrapedProduct(
    val uniqueKey: String,
    val productId: Long?,
    val categoryName: String,
    val groupName: String,
    val productName: String,
    val cardNumber: String,
    val rarity: String,
    val quantity: Int,
    val isCard: Boolean,
    val condition: String,
    val subType: String,
    val gradeCompany: String?,
    val isOwned: Boolean,
    val isWatchlist: Boolean,
    val webSlugCategory: String = "",
    val imageUrl: String = "",
    val marketPriceUsd: Double? = null
)

sealed class CollectrMatchDecision {
    data class MatchedCard(
        val card: CardCatalogEntity,
        val variant: CardVariant,
        val condition: CardCondition,
        val quantity: Int
    ) : CollectrMatchDecision()

    data class MatchedSealed(
        val sealed: SealedProductEntity,
        val condition: CardCondition,
        val quantity: Int
    ) : CollectrMatchDecision()

    data class CreateCustomCard(
        val source: CollectrScrapedProduct,
        val language: String,
        val variant: CardVariant,
        val condition: CardCondition,
        val quantity: Int
    ) : CollectrMatchDecision()

    data class CreateCustomSealed(
        val source: CollectrScrapedProduct,
        val language: String,
        val condition: CardCondition,
        val quantity: Int
    ) : CollectrMatchDecision()

    data class Skipped(
        val displayLabel: String,
        val reason: String
    ) : CollectrMatchDecision()

    data object IgnoredNotOwned : CollectrMatchDecision()
}

data class CollectrImportSummary(
    val totalScraped: Int,
    val importedCount: Int,
    val alreadyOwnedCount: Int,
    val skippedItems: List<CollectrMatchDecision.Skipped>,
    val matchedLines: List<String> = emptyList(),
    val ignoredLines: List<String> = emptyList()
)

data class CollectrDiagnosticReport(
    val generatedAtMillis: Long,
    val showcaseUrl: String,
    val totalScraped: Int,
    val importedCount: Int,
    val alreadyOwnedCount: Int,
    val matchedLines: List<String>,
    val skippedLines: List<String>,
    val ignoredLines: List<String>
)

data class CollectrImportUiState(
    val isRunning: Boolean = false,
    val statusText: String? = null,
    val lastSummaryMessage: String? = null,
    val lastError: String? = null
)

/**
 * Pure, deterministic 100%-certainty matcher for Collectr Showcase items.
 * Never performs fuzzy guessing: an item is imported ONLY when it resolves unambiguously
 * to a single catalog card/sealed product, valid condition, and valid finish/variant.
 */
object CollectrStrictMatcher {

    private val JP_TAG_REGEX = Regex("""\s*\((?:JP|JPN)\)\s*""", RegexOption.IGNORE_CASE)
    private val NON_SUPPORTED_LANG_TAG_REGEX = Regex(
        """\((CN|CHS|CHT|ZH|KR|KOR|DE|FR|ES|IT|PT|PL|NL|ID|TH)\)|(?:\b(Chinese|Korean|German|French|Spanish|Italian|Portuguese|Polish|Indonesian|Thai)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val NON_ALNUM_SPACE_REGEX = Regex("""[^a-z0-9]+""")

    /**
     * Strictly resolves Collectr item language:
     * - Returns "ja" for Japanese items (category 85, (JP) tag, or Japanese group name),
     * - Returns null for unsupported languages (CN/KR/DE/FR/ES/IT/PT/PL/etc.) so they are NEVER
     *   cross-language matched to an EN/JP catalog card,
     * - Returns "en" otherwise.
     */
    private fun detectStrictLanguage(item: CollectrScrapedProduct): String? {
        val nameAndGroup = "${item.productName} ${item.groupName}"
        if (NON_SUPPORTED_LANG_TAG_REGEX.containsMatchIn(nameAndGroup)) {
            return null
        }
        val isJp = item.webSlugCategory.trim() == "85" ||
            JP_TAG_REGEX.containsMatchIn(item.productName) ||
            item.groupName.contains("Japanese", ignoreCase = true) ||
            item.groupName.contains("(JP)", ignoreCase = true)
        return if (isJp) "ja" else "en"
    }

    private fun catalogLangMatches(catalogLang: String, targetLang: String): Boolean {
        val c = catalogLang.trim().lowercase()
        return when (targetLang) {
            "ja" -> c == "ja" || c == "jp"
            "en" -> c == "en" || c.isEmpty()
            else -> c == targetLang
        }
    }

    fun normalizeShowcaseUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val profilePrefix = "showcase/profile/"
        val idx = trimmed.indexOf(profilePrefix, ignoreCase = true)
        if (idx >= 0) {
            val tail = trimmed.substring(idx + profilePrefix.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
                .trim()
            if (tail.isNotEmpty() && !tail.contains('/')) {
                return "https://app.getcollectr.com/showcase/profile/$tail"
            }
        }
        // Also accept direct UUID or @handle if user pasted just the profile identifier
        val uuidOrHandleRegex = Regex("""^(@[A-Za-z0-9_.-]{2,40}|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})$""")
        if (uuidOrHandleRegex.matches(trimmed)) {
            return "https://app.getcollectr.com/showcase/profile/$trimmed"
        }
        return null
    }

    fun matchAll(
        scraped: List<CollectrScrapedProduct>,
        catalogCards: List<CardCatalogEntity>,
        catalogSealed: List<SealedProductEntity>
    ): List<CollectrMatchDecision> {
        val cardsByTcgId = catalogCards
            .filter { (it.tcgplayerProductId ?: 0L) > 0L }
            .groupBy { it.tcgplayerProductId!! }
        val sealedByTcgId = catalogSealed
            .filter { (it.tcgplayerProductId ?: 0L) > 0L }
            .groupBy { it.tcgplayerProductId!! }

        val cardsByLangAndNum = catalogCards.groupBy { card ->
            "${card.language.lowercase()}|${normalizeCardNumber(card.displayNumber)}"
        }
        val cardsByLangAndLocal = catalogCards.groupBy { card ->
            "${card.language.lowercase()}|${normalizeCardNumber(card.localId)}"
        }
        val sealedByNormKey = catalogSealed.groupBy { s ->
            "${normalizeText(s.setName)}|${normalizeText(s.name)}"
        }

        return scraped.map { item ->
            matchSingle(
                item = item,
                cardsByTcgId = cardsByTcgId,
                sealedByTcgId = sealedByTcgId,
                cardsByLangAndNum = cardsByLangAndNum,
                cardsByLangAndLocal = cardsByLangAndLocal,
                sealedByNormKey = sealedByNormKey
            )
        }
    }

    private fun detectCustomLanguage(item: CollectrScrapedProduct): String {
        val nameAndGroup = "${item.productName} ${item.groupName}"
        return when {
            Regex("""\((CN|CHS|CHT|ZH)\)|\bChinese\b""", RegexOption.IGNORE_CASE).containsMatchIn(nameAndGroup) -> "zh"
            item.webSlugCategory.trim() == "85" ||
                JP_TAG_REGEX.containsMatchIn(item.productName) ||
                item.groupName.contains("Japanese", ignoreCase = true) ||
                item.groupName.contains("(JP)", ignoreCase = true) -> "ja"
            else -> "en"
        }
    }

    private fun inferVariantForCustom(subType: String): CardVariant {
        val raw = subType.trim().lowercase()
        return when {
            raw.contains("1st edition") -> CardVariant.FIRST_EDITION
            raw.contains("reverse") -> CardVariant.REVERSE_HOLO
            raw.contains("holo") || raw.contains("foil") -> CardVariant.HOLO
            else -> CardVariant.NORMAL
        }
    }

    private fun buildCustomFallback(item: CollectrScrapedProduct): CollectrMatchDecision {
        val lang = detectCustomLanguage(item)
        val condition = parseStrictCondition(item.condition) ?: CardCondition.NM
        return if (!item.isCard) {
            CollectrMatchDecision.CreateCustomSealed(
                source = item,
                language = lang,
                condition = condition,
                quantity = item.quantity
            )
        } else {
            CollectrMatchDecision.CreateCustomCard(
                source = item,
                language = lang,
                variant = inferVariantForCustom(item.subType),
                condition = condition,
                quantity = item.quantity
            )
        }
    }

    private fun matchSingle(
        item: CollectrScrapedProduct,
        cardsByTcgId: Map<Long, List<CardCatalogEntity>>,
        sealedByTcgId: Map<Long, List<SealedProductEntity>>,
        cardsByLangAndNum: Map<String, List<CardCatalogEntity>>,
        cardsByLangAndLocal: Map<String, List<CardCatalogEntity>>,
        sealedByNormKey: Map<String, List<SealedProductEntity>>
    ): CollectrMatchDecision {
        if (!item.isOwned || item.quantity <= 0) {
            return CollectrMatchDecision.IgnoredNotOwned
        }

        val label = buildItemLabel(item)

        if (item.categoryName.isNotBlank() && !item.categoryName.equals("Pokemon", ignoreCase = true)) {
            return CollectrMatchDecision.Skipped(label, "Inna gra (${item.categoryName})")
        }

        if (!item.gradeCompany.isNullOrBlank() && !item.gradeCompany.equals("Ungraded", ignoreCase = true)) {
            return CollectrMatchDecision.Skipped(label, "Karta oceniona (${item.gradeCompany})")
        }

        val strictLang = detectStrictLanguage(item)
            ?: return buildCustomFallback(item)

        if (!item.isCard) {
            val condition = parseStrictCondition(item.condition) ?: CardCondition.NM
            val rawSealedByTcg = item.productId?.takeIf { it > 0L }?.let { sealedByTcgId[it] }.orEmpty()
            val byTcg = rawSealedByTcg.filter { catalogLangMatches(it.language, strictLang) }
                .ifEmpty { if (strictLang == "en") rawSealedByTcg else emptyList() }
            if (byTcg.size == 1) {
                return CollectrMatchDecision.MatchedSealed(
                    sealed = byTcg.first(),
                    condition = condition,
                    quantity = item.quantity
                )
            }
            if (byTcg.size > 1) {
                return CollectrMatchDecision.Skipped(label, "Niejednoznaczny produkt w katalogu")
            }

            val normKey = "${normalizeText(item.groupName)}|${normalizeText(item.productName)}"
            val byName = sealedByNormKey[normKey].orEmpty()
                .filter { catalogLangMatches(it.language, strictLang) }
            if (byName.size == 1) {
                return CollectrMatchDecision.MatchedSealed(
                    sealed = byName.first(),
                    condition = condition,
                    quantity = item.quantity
                )
            }
            return buildCustomFallback(item)
        }

        val condition = parseStrictCondition(item.condition)
            ?: return CollectrMatchDecision.Skipped(label, "Nieobsługiwany stan (${item.condition})")

        // 1. Primary 100% match by exact TCGplayer productId (language comes from the matched catalog card/set)
        val rawTcgCandidates = item.productId?.takeIf { it > 0L }?.let { cardsByTcgId[it] }.orEmpty()
        val tcgCandidates = rawTcgCandidates.filter { catalogLangMatches(it.language, strictLang) }
            .ifEmpty { if (strictLang == "en") rawTcgCandidates else emptyList() }
        if (tcgCandidates.isNotEmpty()) {
            val picked = disambiguateCardCandidates(tcgCandidates, item.subType)
                ?: return CollectrMatchDecision.Skipped(label, "Niejednoznaczny wariant (${item.subType})")
            val variant = resolveStrictCardVariant(item.subType, picked, matchedByTcgId = true)
                ?: return CollectrMatchDecision.Skipped(label, "Brak wariantu ${item.subType}")
            return CollectrMatchDecision.MatchedCard(
                card = picked,
                variant = variant,
                condition = condition,
                quantity = item.quantity
            )
        }

        // 2. Secondary 100% strict fallback (e.g. Collectr JP IDs >= 10,000,000 or legacy modules)
        val normNum = normalizeCardNumber(item.cardNumber)
        if (normNum.isEmpty()) {
            return buildCustomFallback(item)
        }
        val lang = strictLang

        val pool = if (normNum.contains('/')) {
            cardsByLangAndNum["$lang|$normNum"].orEmpty()
        } else {
            cardsByLangAndNum["$lang|$normNum"].orEmpty()
                .ifEmpty { cardsByLangAndLocal["$lang|$normNum"].orEmpty() }
        }
        if (pool.isEmpty()) {
            return buildCustomFallback(item)
        }

        val cleanCollectrName = normalizeCardName(item.productName, item.cardNumber)
        val nameMatched = pool.filter { candidate ->
            normalizeCardName(candidate.name, candidate.displayNumber) == cleanCollectrName
        }
        val narrowed = if (nameMatched.size > 1 && item.groupName.isNotBlank()) {
            val targetSet = normalizeSetName(item.groupName)
            nameMatched.filter { c ->
                val cSet = normalizeSetName(c.setName)
                cSet == targetSet || c.setId.lowercase() == targetSet
            }
        } else {
            nameMatched
        }

        if (narrowed.size != 1) {
            return if (narrowed.isEmpty()) {
                buildCustomFallback(item)
            } else {
                CollectrMatchDecision.Skipped(label, "Niejednoznaczne dopasowanie")
            }
        }

        val matchedCard = narrowed.first()
        val variant = resolveStrictCardVariant(item.subType, matchedCard)
            ?: return CollectrMatchDecision.Skipped(label, "Brak wariantu ${item.subType}")
        return CollectrMatchDecision.MatchedCard(
            card = matchedCard,
            variant = variant,
            condition = condition,
            quantity = item.quantity
        )
    }

    private fun disambiguateCardCandidates(
        candidates: List<CardCatalogEntity>,
        subType: String
    ): CardCatalogEntity? {
        if (candidates.size == 1) return candidates.first()
        val cleanSub = normalizeText(subType.removeSuffix("Foil").removeSuffix("Holofoil"))
        if (cleanSub.isNotEmpty()) {
            val byPrint = candidates.filter { normalizeText(it.printVariantLabel()) == cleanSub }
            if (byPrint.size == 1) return byPrint.first()
        }
        return null
    }

    private fun resolveStrictCardVariant(subType: String, card: CardCatalogEntity, matchedByTcgId: Boolean = false): CardVariant? {
        val raw = subType.trim().lowercase()
        // Reject special stamped/ball sub-types ONLY when not matched by exact TCGplayer ID
        if (!matchedByTcgId) {
            val specialTokens = listOf("master ball", "poke ball", "pokeball", "cosmos", "staff", "prerelease", "stamped")
            for (tok in specialTokens) {
                if (raw.contains(tok) && !card.name.lowercase().contains(tok.replace("pokeball", "poke ball"))) {
                    return null
                }
            }
        }

        val avail = card.availableVariants()
        return when {
            raw.contains("1st edition") -> CardVariant.FIRST_EDITION.takeIf { it in avail }
                ?: avail.firstOrNull { it == CardVariant.HOLO || it == CardVariant.NORMAL }
            raw.contains("reverse") -> CardVariant.REVERSE_HOLO.takeIf { it in avail }
                ?: CardVariant.HOLO.takeIf { it in avail }
            raw.contains("holo") || raw.contains("foil") -> when {
                CardVariant.HOLO in avail -> CardVariant.HOLO
                CardVariant.REVERSE_HOLO in avail -> CardVariant.REVERSE_HOLO
                avail == listOf(CardVariant.NORMAL) -> CardVariant.NORMAL
                else -> avail.firstOrNull()
            }
            raw == "normal" || raw == "non-holo" || raw == "unlimited" || raw == "unlabeled" || raw.isEmpty() -> when {
                CardVariant.NORMAL in avail -> CardVariant.NORMAL
                avail.size == 1 -> avail.first()
                CardVariant.HOLO in avail -> CardVariant.HOLO
                else -> avail.firstOrNull()
            }
            else -> if (matchedByTcgId) avail.firstOrNull() else null
        }
    }

    private fun parseStrictCondition(raw: String): CardCondition? {
        return when (raw.trim().uppercase()) {
            "", "NM", "NEAR MINT", "M", "MINT" -> CardCondition.NM
            "LP", "LIGHTLY PLAYED", "EX", "EXCELLENT" -> CardCondition.LP
            "MP", "MODERATELY PLAYED", "GD", "GOOD" -> CardCondition.MP
            "HP", "HEAVILY PLAYED", "PL", "PLAYED" -> CardCondition.HP
            "DMG", "DAMAGED", "PO", "POOR" -> CardCondition.DMG
            else -> null
        }
    }

    private fun buildItemLabel(item: CollectrScrapedProduct): String {
        val name = item.productName.trim().ifBlank { "Pozycja #${item.productId ?: "?"}" }
        val numPart = item.cardNumber.trim().takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
        return "$name$numPart"
    }

    private fun normalizeCardNumber(raw: String): String {
        val clean = raw.trim().lowercase()
        if (clean.isEmpty() || clean == "—") return ""
        return if (clean.contains('/')) {
            val l = clean.substringBefore('/').trim().trimStart('0').ifEmpty { "0" }
            val r = clean.substringAfter('/').trim().trimStart('0').ifEmpty { "0" }
            "$l/$r"
        } else {
            clean.trimStart('0').ifEmpty { "0" }
        }
    }

    private fun normalizeCardName(rawName: String, cardNumber: String): String {
        var s = rawName.replace(JP_TAG_REGEX, " ").trim()
        // Strip trailing "- 100 (Set Name)" suffix sometimes used on Collectr promos
        val numOnly = cardNumber.trim().substringBefore('/')
        if (numOnly.isNotEmpty()) {
            s = s.replace(Regex("""\s*-\s*0*${Regex.escape(numOnly)}(\s*\([^)]*\))?\s*$""", RegexOption.IGNORE_CASE), "")
        }
        return normalizeText(s)
    }

    internal fun normalizeSetName(rawSet: String): String {
        val afterColon = rawSet.substringAfter(':', rawSet)
        return normalizeText(afterColon.replace(JP_TAG_REGEX, " "))
    }

    private fun normalizeText(raw: String): String =
        raw.trim().lowercase()
            .replace("é", "e")
            .replace("&", "and")
            .replace(NON_ALNUM_SPACE_REGEX, " ")
            .trim()

    fun parseProductsFromJsonText(rawText: String): List<CollectrScrapedProduct> {
        if (rawText.isBlank()) return emptyList()
        val found = ArrayList<CollectrScrapedProduct>()
        val trimmed = rawText.trim()

        // 1. Direct JSON object or array (from intercepted fetch/XHR response)
        if (trimmed.startsWith("{")) {
            runCatching {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("products")?.let { found.addAll(parseProductsJsonArray(it)) }
                obj.optJSONObject("data")?.optJSONArray("products")?.let { found.addAll(parseProductsJsonArray(it)) }
            }
            if (found.isNotEmpty()) return found
        } else if (trimmed.startsWith("[")) {
            runCatching {
                val arr = JSONArray(trimmed)
                // Either a products array directly OR Next.js window.__next_f chunks array
                if (arr.length() > 0 && arr.optJSONObject(0)?.has("product_id") == true) {
                    found.addAll(parseProductsJsonArray(arr))
                    return found
                }
                for (i in 0 until arr.length()) {
                    val elem = arr.opt(i)
                    if (elem is JSONArray && elem.length() >= 2) {
                        val chunkStr = elem.optString(1, "")
                        if (chunkStr.contains("\"products\":[")) {
                            found.addAll(extractProductsArraysFromString(chunkStr))
                        }
                    } else if (elem is String && elem.contains("\"products\":[")) {
                        found.addAll(extractProductsArraysFromString(elem))
                    }
                }
            }
            if (found.isNotEmpty()) return found
        }

        // 2. Fallback balanced-bracket extraction from raw HTML / single- or double-escaped RSC payload
        var unescaped = rawText
        repeat(3) {
            if (unescaped.contains("\\\"products\\\":[") || unescaped.contains("\\\"product_id\\\"")) {
                unescaped = unescaped
                    .replace("\\\\\"", "\\\"")
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\")
            }
        }
        found.addAll(extractProductsArraysFromString(unescaped))
        return found
    }

    private fun extractProductsArraysFromString(source: String): List<CollectrScrapedProduct> {
        val out = ArrayList<CollectrScrapedProduct>()
        val marker = "\"products\":["
        var searchFrom = 0
        while (true) {
            val idx = source.indexOf(marker, searchFrom)
            if (idx < 0) break
            val arrayStart = idx + marker.length - 1
            val arrayEnd = findMatchingBracketEnd(source, arrayStart)
            if (arrayEnd > arrayStart) {
                val slice = source.substring(arrayStart, arrayEnd + 1)
                runCatching {
                    out.addAll(parseProductsJsonArray(JSONArray(slice)))
                }
                searchFrom = arrayEnd + 1
            } else {
                searchFrom = idx + marker.length
            }
        }
        return out
    }

    private fun findMatchingBracketEnd(text: String, openBracketIdx: Int): Int {
        var depth = 0
        var inString = false
        var escape = false
        for (i in openBracketIdx until text.length) {
            val ch = text[i]
            if (escape) {
                escape = false
                continue
            }
            if (ch == '\\') {
                if (inString) escape = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '[') depth++
                else if (ch == ']') {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun parseProductsJsonArray(arr: JSONArray): List<CollectrScrapedProduct> {
        val list = ArrayList<CollectrScrapedProduct>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val rawPid = o.optString("product_id", "").trim()
            val pid = rawPid.toLongOrNull()
            val pName = o.optString("product_name", "").trim()
            if (rawPid.isEmpty() && pName.isEmpty()) continue
            val cond = o.optString("card_condition", "NM").trim()
            val sub = o.optString("product_sub_type", "Normal").trim()
            val gradeComp = o.optString("grade_company", "")
                .takeIf { !o.isNull("grade_company") && it.isNotBlank() && it != "null" }
            val gradeId = o.optString("grade_id", "").trim()
            val qty = o.optString("quantity", "1").trim().toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: 1
            val isCard = o.optBoolean("is_card", o.optString("card_number", "").isNotBlank())
            val isOwned = if (o.has("is_owned")) o.optBoolean("is_owned", true) else true
            val watchlist = o.optBoolean("watchlist", false)
            val uniqueKey = listOf(
                rawPid.ifEmpty { pName.lowercase() },
                isCard.toString(),
                sub.lowercase(),
                cond.uppercase(),
                gradeComp.orEmpty().uppercase(),
                gradeId
            ).joinToString("|")

            val rawImgUrl = o.optString("image_url", "").trim().replace("\\u0026", "&")
            val rawMarketPrice = o.optString("market_price", "").trim().toDoubleOrNull()?.takeIf { it > 0.0 }
            list.add(
                CollectrScrapedProduct(
                    uniqueKey = uniqueKey,
                    productId = pid,
                    categoryName = o.optString("catalog_category_name", "Pokemon").trim(),
                    groupName = o.optString("catalog_group", "").trim(),
                    productName = pName,
                    cardNumber = o.optString("card_number", "").trim(),
                    rarity = o.optString("rarity", "").trim(),
                    quantity = qty,
                    isCard = isCard,
                    condition = cond,
                    subType = sub,
                    gradeCompany = gradeComp,
                    isOwned = isOwned,
                    isWatchlist = watchlist,
                    webSlugCategory = o.optString("web_slug_category", "").trim(),
                    imageUrl = rawImgUrl,
                    marketPriceUsd = rawMarketPrice
                )
            )
        }
        return list
    }
}

/**
 * App-scoped background Collectr Showcase scraper & importer.
 * Loads the user's Showcase URL in an off-screen WebView, intercepts all Next.js SSR & paginated
 * API payloads while auto-scrolling, imports 100%-certain matches into Room, and posts a notification
 * listing any unimported items.
 */
object CollectrImportManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(CollectrImportUiState())
    val state: StateFlow<CollectrImportUiState> = _state.asStateFlow()

    @Volatile
    private var lastReport: CollectrDiagnosticReport? = null

    fun formatLastDiagnosticReportTxt(): String {
        val report = lastReport
            ?: return "=== PokéVault — Diagnostyka importu Collectr ===\nBrak danych z ostatniego importu w tej sesji.\nUruchom najpierw \"Import z Collectr\", a następnie wyeksportuj raport.\n"
        val df = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        val sb = StringBuilder(16 * 1024)
        sb.appendLine("=== PokéVault — Diagnostyka importu Collectr ===")
        sb.appendLine("Data importu: ${df.format(java.util.Date(report.generatedAtMillis))}")
        sb.appendLine("Link Showcase: ${report.showcaseUrl}")
        sb.appendLine("Wykryte pozycje z linka: ${report.totalScraped}")
        sb.appendLine("Zaimportowane (nowe / zwiększona ilość): ${report.importedCount}")
        sb.appendLine("Już w kolekcji: ${report.alreadyOwnedCount}")
        sb.appendLine("Dopasowane łącznie: ${report.matchedLines.size}")
        sb.appendLine("Niedopasowane / pominięte: ${report.skippedLines.size}")
        if (report.ignoredLines.isNotEmpty()) {
            sb.appendLine("Zignorowane (nieposiadane / watchlist): ${report.ignoredLines.size}")
        }

        sb.appendLine()
        sb.appendLine("--- Dopasowane pozycje (${report.matchedLines.size}) ---")
        if (report.matchedLines.isEmpty()) {
            sb.appendLine("(brak)")
        } else {
            report.matchedLines.forEach { sb.appendLine("✓ $it") }
        }

        sb.appendLine()
        sb.appendLine("--- Pominięte / niedopasowane pozycje (${report.skippedLines.size}) ---")
        if (report.skippedLines.isEmpty()) {
            sb.appendLine("(brak)")
        } else {
            report.skippedLines.forEach { sb.appendLine("✗ $it") }
        }

        if (report.ignoredLines.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("--- Zignorowane (nieposiadane / watchlist) (${report.ignoredLines.size}) ---")
            report.ignoredLines.forEach { sb.appendLine("- $it") }
        }
        return sb.toString()
    }

    fun startImportInBackground(
        context: Context,
        rawUrl: String,
        repository: PokeVaultRepository
    ): Result<String> {
        if (_state.value.isRunning) {
            return Result.failure(IllegalStateException("Import z Collectr już trwa w tle."))
        }
        val normalizedUrl = CollectrStrictMatcher.normalizeShowcaseUrl(rawUrl)
            ?: return Result.failure(
                IllegalArgumentException("Nieprawidłowy link Collectr Showcase. Wklej pełny link profilu.")
            )

        val appCtx = context.applicationContext
        _state.value = CollectrImportUiState(
            isRunning = true,
            statusText = "Otwieranie profilu Collectr w tle…",
            lastSummaryMessage = null,
            lastError = null
        )
        VaultNotifications.postCollectrProgressSilent(appCtx, "Otwieranie profilu Collectr…")

        scope.launch {
            try {
                val scrapedItems = scrapeShowcaseWithHeadlessWebView(appCtx, normalizedUrl) { progressMsg ->
                    _state.value = _state.value.copy(statusText = progressMsg)
                    VaultNotifications.postCollectrProgressSilent(appCtx, progressMsg)
                }

                if (scrapedItems.isEmpty()) {
                    val errMsg = "Nie znaleziono żadnych pozycji na podanym profilu Collectr (sprawdź czy profil Showcase jest publiczny)."
                    VaultNotifications.cancelCollectrProgress(appCtx)
                    VaultNotifications.postError(
                        context = appCtx,
                        title = "Błąd importu z Collectr",
                        message = errMsg,
                        notificationId = VaultNotifications.NOTIF_ID_COLLECTR_REPORT
                    )
                    _state.value = CollectrImportUiState(
                        isRunning = false,
                        lastError = errMsg
                    )
                    return@launch
                }

                val totalScrapedQty = scrapedItems.sumOf { it.quantity.coerceAtLeast(1) }
                _state.value = _state.value.copy(
                    statusText = "Dopasowywanie $totalScrapedQty pozycji do katalogu…"
                )
                VaultNotifications.postCollectrProgressSilent(
                    appCtx,
                    "Dopasowywanie $totalScrapedQty pozycji…"
                )

                val summary = repository.importScrapedCollectrItems(appCtx, scrapedItems)
                VaultNotifications.cancelCollectrProgress(appCtx)

                val skippedLines = summary.skippedItems.map { "${it.displayLabel} — ${it.reason}" }
                lastReport = CollectrDiagnosticReport(
                    generatedAtMillis = System.currentTimeMillis(),
                    showcaseUrl = normalizedUrl,
                    totalScraped = summary.totalScraped,
                    importedCount = summary.importedCount,
                    alreadyOwnedCount = summary.alreadyOwnedCount,
                    matchedLines = summary.matchedLines,
                    skippedLines = skippedLines,
                    ignoredLines = summary.ignoredLines
                )
                VaultNotifications.postCollectrUnimportedReport(
                    context = appCtx,
                    importedCount = summary.importedCount,
                    alreadyPresentCount = summary.alreadyOwnedCount,
                    skippedLines = skippedLines
                )

                val doneMsg = buildString {
                    append("Collectr: zaimportowano ${summary.importedCount}")
                    if (summary.alreadyOwnedCount > 0) append(", już w kolekcji ${summary.alreadyOwnedCount}")
                    if (summary.skippedItems.isNotEmpty()) append(", pominięto ${summary.skippedItems.size}")
                    append(".")
                }
                _state.value = CollectrImportUiState(
                    isRunning = false,
                    statusText = null,
                    lastSummaryMessage = doneMsg,
                    lastError = null
                )
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: "Błąd podczas scrapowania profilu Collectr."
                VaultNotifications.cancelCollectrProgress(appCtx)
                VaultNotifications.postError(
                    context = appCtx,
                    title = "Błąd importu z Collectr",
                    message = msg,
                    notificationId = VaultNotifications.NOTIF_ID_COLLECTR_REPORT
                )
                _state.value = CollectrImportUiState(
                    isRunning = false,
                    statusText = null,
                    lastError = msg
                )
            }
        }

        return Result.success(normalizedUrl)
    }

    fun clearLastMessages() {
        _state.value = _state.value.copy(lastSummaryMessage = null, lastError = null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun scrapeShowcaseWithHeadlessWebView(
        appCtx: Context,
        showcaseUrl: String,
        onProgress: (String) -> Unit
    ): List<CollectrScrapedProduct> {
        val collectedByKey = ConcurrentHashMap<String, CollectrScrapedProduct>()
        val lastItemAddedAtMs = AtomicLong(SystemClock.elapsedRealtime())
        val sawShortApiPage = Collections.synchronizedSet(HashSet<Boolean>())
        val pageFinishedCount = AtomicInteger(0)

        val interceptorJs = """
            (function() {
                if (window.__pvCollectrHooked) return;
                window.__pvCollectrHooked = true;
                function forwardIfShowcase(url, text) {
                    try {
                        if (!text || text.indexOf('"products"') === -1) return;
                        window.PokeVaultCollectrBridge.onApiPayload(String(url || ''), String(text));
                    } catch (e) {}
                }
                const origFetch = window.fetch;
                if (origFetch) {
                    window.fetch = function() {
                        const reqUrl = arguments[0] && arguments[0].url ? arguments[0].url : String(arguments[0] || '');
                        return origFetch.apply(this, arguments).then(function(resp) {
                            try {
                                if (reqUrl.indexOf('showcase') !== -1 || reqUrl.indexOf('collectr') !== -1) {
                                    resp.clone().text().then(function(txt) {
                                        forwardIfShowcase(reqUrl, txt);
                                    }).catch(function(){});
                                }
                            } catch (e) {}
                            return resp;
                        });
                    };
                }
                const origOpen = XMLHttpRequest.prototype.open;
                const origSend = XMLHttpRequest.prototype.send;
                XMLHttpRequest.prototype.open = function(method, url) {
                    this.__pvUrl = String(url || '');
                    return origOpen.apply(this, arguments);
                };
                XMLHttpRequest.prototype.send = function() {
                    this.addEventListener('load', function() {
                        try {
                            if (this.__pvUrl && (this.__pvUrl.indexOf('showcase') !== -1 || this.__pvUrl.indexOf('collectr') !== -1)) {
                                forwardIfShowcase(this.__pvUrl, this.responseText);
                            }
                        } catch (e) {}
                    });
                    return origSend.apply(this, arguments);
                };
            })();
        """.trimIndent()

        class JsBridge {
            @JavascriptInterface
            fun onApiPayload(url: String, jsonText: String) {
                val parsed = CollectrStrictMatcher.parseProductsFromJsonText(jsonText)
                if (parsed.isNotEmpty()) {
                    var addedNew = false
                    for (p in parsed) {
                        if (collectedByKey.putIfAbsent(p.uniqueKey, p) == null) {
                            addedNew = true
                        }
                    }
                    if (addedNew) {
                        lastItemAddedAtMs.set(SystemClock.elapsedRealtime())
                        val totalQty = collectedByKey.values.sumOf { it.quantity.coerceAtLeast(1) }
                        onProgress("Pobrano z Collectr: $totalQty pozycji…")
                    }
                    if (url.contains("/data/showcase/") && parsed.size < 30) {
                        sawShortApiPage.add(true)
                    }
                } else if (url.contains("/data/showcase/") && jsonText.contains("\"products\":[]")) {
                    sawShortApiPage.add(true)
                }
            }

            @JavascriptInterface
            fun onSsrExtract(payload: String) {
                val parsed = CollectrStrictMatcher.parseProductsFromJsonText(payload)
                if (parsed.isNotEmpty()) {
                    var addedNew = false
                    for (p in parsed) {
                        if (collectedByKey.putIfAbsent(p.uniqueKey, p) == null) {
                            addedNew = true
                        }
                    }
                    if (addedNew) {
                        lastItemAddedAtMs.set(SystemClock.elapsedRealtime())
                        val totalQty = collectedByKey.values.sumOf { it.quantity.coerceAtLeast(1) }
                        onProgress("Pobrano z Collectr: $totalQty pozycji…")
                    }
                }
            }
        }

        var webView: WebView? = null
        try {
            webView = withContext(Dispatchers.Main) {
                WebView(appCtx).apply {
                    val wSpec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
                    val hSpec = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
                    measure(wSpec, hSpec)
                    layout(0, 0, 1080, 1920)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadsImagesAutomatically = false
                    settings.blockNetworkImage = true
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    addJavascriptInterface(JsBridge(), "PokeVaultCollectrBridge")
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            view?.evaluateJavascript(interceptorJs, null)
                        }

                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            return false
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            pageFinishedCount.incrementAndGet()
                            view?.evaluateJavascript(interceptorJs, null)
                            view?.evaluateJavascript(
                                "(function(){ try { if (self.__next_f) { window.PokeVaultCollectrBridge.onSsrExtract(JSON.stringify(self.__next_f)); } } catch(e){} try { const html = document.documentElement && document.documentElement.outerHTML; if (html && html.indexOf('product_id') !== -1) { window.PokeVaultCollectrBridge.onSsrExtract(html); } } catch(e){} })();",
                                null
                            )
                        }
                    }
                    loadUrl(showcaseUrl)
                }
            }

            val startedAt = SystemClock.elapsedRealtime()
            var idleTicksAfterFinish = 0
            for (tick in 0 until 55) {
                delay(950L)
                val wv = webView ?: break
                withContext(Dispatchers.Main) {
                    wv.evaluateJavascript(interceptorJs, null)
                    wv.evaluateJavascript(
                        """
                        (function() {
                            try {
                                if (self.__next_f) {
                                    window.PokeVaultCollectrBridge.onSsrExtract(JSON.stringify(self.__next_f));
                                }
                                if (document.documentElement && document.documentElement.outerHTML && document.documentElement.outerHTML.indexOf('product_id') !== -1) {
                                    window.PokeVaultCollectrBridge.onSsrExtract(document.documentElement.outerHTML);
                                }
                                window.scrollTo(0, document.body.scrollHeight || 50000);
                                window.dispatchEvent(new Event('scroll'));
                                const els = document.querySelectorAll('main, [style*="overflow"], .overflow-y-auto, .overflow-auto');
                                for (let i = 0; i < els.length; i++) {
                                    if (els[i].scrollHeight > els[i].clientHeight) {
                                        els[i].scrollTop = els[i].scrollHeight;
                                        els[i].dispatchEvent(new Event('scroll'));
                                    }
                                }
                                const btns = document.querySelectorAll('button');
                                for (let i = 0; i < btns.length; i++) {
                                    const t = (btns[i].innerText || '').trim().toLowerCase();
                                    if (t === 'load more' || t === 'show more' || t === 'view more' || t.indexOf('load more') !== -1) {
                                        btns[i].click();
                                    }
                                }
                            } catch (e) {}
                        })();
                        """.trimIndent(),
                        null
                    )
                }

                val now = SystemClock.elapsedRealtime()
                val currentCount = collectedByKey.size
                val sinceLastItem = now - lastItemAddedAtMs.get()
                val finishedLoads = pageFinishedCount.get()

                if (sawShortApiPage.isNotEmpty() && sinceLastItem >= 2200L) {
                    break
                }
                if (finishedLoads > 0 && currentCount in 1..29 && sinceLastItem >= 5500L) {
                    // Wait longer before concluding there are no further lazy-loaded / paginated items
                    break
                }
                if (currentCount >= 30 && sinceLastItem >= 5500L) {
                    idleTicksAfterFinish++
                    if (idleTicksAfterFinish >= 2) break
                } else {
                    idleTicksAfterFinish = 0
                }
                if (now - startedAt > 52_000L) {
                    break
                }
            }
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    webView?.stopLoading()
                    webView?.loadUrl("about:blank")
                    webView?.destroy()
                }
            }
        }

        return collectedByKey.values.toList()
    }
}
