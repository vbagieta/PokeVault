package com.example.data.remote

import com.example.data.local.SetEntity
import com.example.domain.model.effectiveApiSetId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class TcgplayerPriceQuote(
    val tcgplayerId: Long,
    val marketUsd: Double? = null,
    val lowUsd: Double? = null,
    val marketHoloUsd: Double? = null,
    val lowHoloUsd: Double? = null
) {
    val hasAnyPrice: Boolean
        get() = listOf(marketUsd, lowUsd, marketHoloUsd, lowHoloUsd).any { it != null && it > 0.0 }
}

private data class TcgCsvGroupMeta(
    val categoryId: Int,
    val groupId: Int,
    val name: String,
    val abbreviation: String
)

/**
 * Fetches USD market & low prices for TCGplayer product IDs using:
 * 1. Fast bulk set-level JSON feeds from TCGCSV (categories 3 = EN, 85 = JP),
 * 2. Direct per-product fallback via TCGplayer public pricepoints & details endpoints,
 * plus live USD -> PLN exchange rates from NBP.
 */
class TcgplayerPriceClient {

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedGroupsAtMs: Long = 0L
    @Volatile
    private var cachedGroupsByCategory: Map<Int, List<TcgCsvGroupMeta>> = emptyMap()

    suspend fun fetchUsdPlnRate(): Double? = withContext(Dispatchers.IO) {
        val body = httpGetText(NBP_USD_RATE_URL) ?: return@withContext null
        runCatching {
            val json = JSONObject(body)
            val rates = json.optJSONArray("rates") ?: return@runCatching null
            if (rates.length() == 0) return@runCatching null
            rates.optJSONObject(0)?.optDouble("mid", Double.NaN)
                ?.takeIf { !it.isNaN() && it in 2.0..8.0 }
        }.getOrNull()
    }

    suspend fun fetchSingleProductPrice(tcgplayerId: Long): TcgplayerPriceQuote? = withContext(Dispatchers.IO) {
        if (tcgplayerId <= 0L) return@withContext null
        fetchDirectProductQuote(tcgplayerId)
    }

    suspend fun fetchPrices(
        targetIds: Set<Long>,
        installedSets: List<SetEntity> = emptyList(),
        useBulkSetFeeds: Boolean = true,
        directFallbackIds: Set<Long> = emptySet()
    ): Map<Long, TcgplayerPriceQuote> = withContext(Dispatchers.IO) {
        val cleanIds = targetIds.filterTo(HashSet()) { it > 0L }
        if (cleanIds.isEmpty()) return@withContext emptyMap()

        val results = ConcurrentHashMap<Long, TcgplayerPriceQuote>()

        // 1. Bulk group feeds via TCGCSV (fast static CDN) when syncing multiple items or full sets
        if (useBulkSetFeeds && (cleanIds.size > 8 || installedSets.isNotEmpty())) {
            val matchedGroups = resolveMatchingTcgCsvGroups(installedSets)
            if (matchedGroups.isNotEmpty()) {
                val groupSem = Semaphore(10)
                coroutineScope {
                    matchedGroups.map { grp ->
                        async(Dispatchers.IO) {
                            groupSem.withPermit {
                                val quotes = fetchGroupPrices(grp.categoryId, grp.groupId, cleanIds)
                                for ((pid, q) in quotes) {
                                    if (q.hasAnyPrice) {
                                        results[pid] = q
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
        }

        // 2. Direct per-product fallback ONLY for prioritized (owned) IDs missed by bulk feeds
        val fallbackPool = if (directFallbackIds.isNotEmpty()) directFallbackIds else cleanIds
        val missingIds = fallbackPool
            .filter { it > 0L && it in cleanIds && !results.containsKey(it) }
            .take(MAX_DIRECT_FALLBACK_IDS)
        if (missingIds.isNotEmpty()) {
            val directSem = Semaphore(8)
            coroutineScope {
                missingIds.map { pid ->
                    async(Dispatchers.IO) {
                        directSem.withPermit {
                            val quote = fetchDirectProductQuote(pid)
                            if (quote != null && quote.hasAnyPrice) {
                                results[pid] = quote
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        results
    }

    private fun resolveMatchingTcgCsvGroups(sets: List<SetEntity>): List<TcgCsvGroupMeta> {
        if (sets.isEmpty()) return emptyList()
        val needEn = sets.any { !it.language.equals("ja", ignoreCase = true) }
        val needJp = sets.any { it.language.equals("ja", ignoreCase = true) }
        val groupsMap = ensureGroupsLoaded(needEn = needEn, needJp = needJp)
        if (groupsMap.isEmpty()) return emptyList()

        val selected = LinkedHashMap<String, TcgCsvGroupMeta>()
        // Always include EN Miscellaneous group (2374) if EN is active, since promos/tins/UPCs live there
        groupsMap[CATEGORY_POKEMON_EN]?.firstOrNull { it.groupId == 2374 }?.let {
            selected["${it.categoryId}:${it.groupId}"] = it
        }

        for (set in sets) {
            val catId = if (set.language.equals("ja", ignoreCase = true)) CATEGORY_POKEMON_JP else CATEGORY_POKEMON_EN
            val candidates = groupsMap[catId].orEmpty()
            if (candidates.isEmpty()) continue

            val code = set.effectiveApiSetId().trim().lowercase()
            val cleanSetName = normalizeGroupName(set.name)

            for (grp in candidates) {
                val abbr = grp.abbreviation.trim().lowercase()
                val grpName = normalizeGroupName(grp.name)
                val grpAfterColon = normalizeGroupName(grp.name.substringAfter(':', grp.name))
                val codeMatch = code.isNotEmpty() && (abbr == code || grpName.startsWith("$code "))
                val nameMatch = cleanSetName.length >= 4 && (
                    grpName == cleanSetName ||
                        grpAfterColon == cleanSetName ||
                        grpName.endsWith(" $cleanSetName")
                    )
                if (codeMatch || nameMatch) {
                    selected["${grp.categoryId}:${grp.groupId}"] = grp
                }
            }
        }
        return selected.values.toList()
    }

    private fun normalizeGroupName(raw: String): String =
        raw.trim().lowercase()
            .replace("&", "and")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun ensureGroupsLoaded(needEn: Boolean, needJp: Boolean): Map<Int, List<TcgCsvGroupMeta>> {
        val now = System.currentTimeMillis()
        val cur = cachedGroupsByCategory
        val hasEn = !needEn || cur.containsKey(CATEGORY_POKEMON_EN)
        val hasJp = !needJp || cur.containsKey(CATEGORY_POKEMON_JP)
        if (hasEn && hasJp && (now - cachedGroupsAtMs) < GROUPS_CACHE_TTL_MS) {
            return cur
        }
        val updated = HashMap(cur)
        if (needEn && (!updated.containsKey(CATEGORY_POKEMON_EN) || (now - cachedGroupsAtMs) >= GROUPS_CACHE_TTL_MS)) {
            fetchCategoryGroups(CATEGORY_POKEMON_EN)?.let { updated[CATEGORY_POKEMON_EN] = it }
        }
        if (needJp && (!updated.containsKey(CATEGORY_POKEMON_JP) || (now - cachedGroupsAtMs) >= GROUPS_CACHE_TTL_MS)) {
            fetchCategoryGroups(CATEGORY_POKEMON_JP)?.let { updated[CATEGORY_POKEMON_JP] = it }
        }
        cachedGroupsByCategory = updated
        cachedGroupsAtMs = now
        return updated
    }

    private fun fetchCategoryGroups(categoryId: Int): List<TcgCsvGroupMeta>? {
        val body = httpGetText("https://tcgcsv.com/tcgplayer/$categoryId/groups") ?: return null
        return runCatching {
            val arr = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val gid = o.optInt("groupId", -1)
                    if (gid <= 0) continue
                    add(
                        TcgCsvGroupMeta(
                            categoryId = categoryId,
                            groupId = gid,
                            name = o.optString("name", ""),
                            abbreviation = o.optString("abbreviation", "")
                        )
                    )
                }
            }
        }.getOrNull()
    }

    private fun fetchGroupPrices(
        categoryId: Int,
        groupId: Int,
        targetIds: Set<Long>
    ): Map<Long, TcgplayerPriceQuote> {
        val body = httpGetText("https://tcgcsv.com/tcgplayer/$categoryId/$groupId/prices") ?: return emptyMap()
        return runCatching {
            val arr = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyMap()
            class Accumulator {
                var marketNormal: Double? = null
                var lowNormal: Double? = null
                var marketHolo: Double? = null
                var lowHolo: Double? = null
                var hasDedicatedHolofoil: Boolean = false
            }
            val map = HashMap<Long, Accumulator>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pid = o.optLong("productId", -1L)
                if (pid <= 0L || pid !in targetIds) continue
                val market = o.optPositiveDouble("marketPrice") ?: o.optPositiveDouble("midPrice")
                val low = o.optPositiveDouble("lowPrice") ?: o.optPositiveDouble("directLowPrice")
                if (market == null && low == null) continue
                val sub = o.optString("subTypeName", "Normal").trim().lowercase()
                val acc = map.getOrPut(pid) { Accumulator() }
                val isHoloSub = sub.contains("holo") || sub.contains("foil") || sub.contains("1st edition")
                if (!isHoloSub) {
                    if (market != null) acc.marketNormal = market
                    if (low != null) acc.lowNormal = low
                } else {
                    val isPrimaryHolofoil = sub == "holofoil" || sub == "foil"
                    if (isPrimaryHolofoil || !acc.hasDedicatedHolofoil) {
                        if (market != null) acc.marketHolo = market
                        if (low != null) acc.lowHolo = low
                        if (isPrimaryHolofoil) acc.hasDedicatedHolofoil = true
                    } else {
                        if (acc.marketHolo == null && market != null) acc.marketHolo = market
                        if (acc.lowHolo == null && low != null) acc.lowHolo = low
                    }
                }
            }
            map.mapValues { (pid, acc) ->
                TcgplayerPriceQuote(
                    tcgplayerId = pid,
                    marketUsd = acc.marketNormal,
                    lowUsd = acc.lowNormal,
                    marketHoloUsd = acc.marketHolo,
                    lowHoloUsd = acc.lowHolo
                )
            }
        }.getOrDefault(emptyMap())
    }

    private fun fetchDirectProductQuote(tcgplayerId: Long): TcgplayerPriceQuote? {
        var marketNormal: Double? = null
        var marketHolo: Double? = null
        var lowNormal: Double? = null
        var lowHolo: Double? = null

        val ppBody = httpGetText("https://mpapi.tcgplayer.com/v2/product/$tcgplayerId/pricepoints")
        if (!ppBody.isNullOrBlank()) {
            runCatching {
                val trimmed = ppBody.trim()
                val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed).optJSONArray("value")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val pType = o.optString("printingType", "").trim().lowercase()
                        val mkt = o.optPositiveDouble("marketPrice") ?: o.optPositiveDouble("listedMedianPrice")
                        if (mkt != null) {
                            if (pType.contains("foil") || pType.contains("holo")) {
                                marketHolo = mkt
                            } else {
                                marketNormal = mkt
                            }
                        }
                    }
                }
            }
        }

        val detBody = httpGetText("https://mp-search-api.tcgplayer.com/v1/product/$tcgplayerId/details")
        if (!detBody.isNullOrBlank()) {
            runCatching {
                val o = JSONObject(detBody)
                val low = o.optPositiveDouble("lowestPrice") ?: o.optPositiveDouble("lowestPriceWithShipping")
                val mkt = o.optPositiveDouble("marketPrice")
                val foilOnly = o.optBoolean("foilOnly", false)
                if (foilOnly) {
                    if (marketHolo == null && mkt != null) marketHolo = mkt
                    if (low != null) lowHolo = low
                } else {
                    if (marketNormal == null && mkt != null) marketNormal = mkt
                    if (low != null) lowNormal = low
                    if (marketHolo != null && lowHolo == null && low != null && marketNormal == null) {
                        lowHolo = low
                    }
                }
            }
        }

        val quote = TcgplayerPriceQuote(
            tcgplayerId = tcgplayerId,
            marketUsd = marketNormal,
            lowUsd = lowNormal ?: marketNormal,
            marketHoloUsd = marketHolo,
            lowHoloUsd = lowHolo ?: marketHolo
        )
        return quote.takeIf { it.hasAnyPrice }
    }

    private fun JSONObject.optPositiveDouble(key: String): Double? {
        if (isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return v.takeIf { !it.isNaN() && it > 0.0 }
    }

    private fun httpGetText(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Android) PokeVault/3.2")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private companion object {
        const val NBP_USD_RATE_URL = "https://api.nbp.pl/api/exchangerates/rates/a/usd/?format=json"
        const val CATEGORY_POKEMON_EN = 3
        const val CATEGORY_POKEMON_JP = 85
        const val GROUPS_CACHE_TTL_MS = 6L * 60L * 60L * 1000L
        const val MAX_DIRECT_FALLBACK_IDS = 40
    }
}
