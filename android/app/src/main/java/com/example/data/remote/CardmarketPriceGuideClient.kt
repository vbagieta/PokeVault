package com.example.data.remote

import com.squareup.moshi.JsonReader
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class CardmarketPriceEntry(
    val idProduct: Long,
    val trendEur: Double?,
    val trendHoloEur: Double?,
    val avg7Eur: Double?,
    val avgHoloEur: Double? = null,
    val lowEur: Double?,
    val lowHoloEur: Double?
) {
    val hasAnyPrice: Boolean
        get() = listOf(trendEur, trendHoloEur, avg7Eur, avgHoloEur, lowEur, lowHoloEur)
            .any { it != null && it > 0.0 }
}

data class CardmarketPriceGuideResult(
    val createdAt: String?,
    val remoteVersionTag: String?,
    val remoteUpdatedAtMillis: Long? = null,
    val notModified: Boolean = false,
    val pricesByProductId: Map<Long, CardmarketPriceEntry> = emptyMap()
)

/**
 * Streaming client for the official daily Cardmarket Pokémon price guide JSON:
 * https://downloads.s3.cardmarket.com/productCatalog/priceGuide/price_guide_6.json
 *
 * Uses Moshi [JsonReader] streaming so only entries matching [targetProductIds] are kept in RAM.
 */
class CardmarketPriceGuideClient(
    private val moshi: Moshi
) {
    private val nbpAdapter by lazy { moshi.adapter(NbpRateTableDto::class.java) }

    suspend fun fetchEurPlnRate(): Double? = withContext(Dispatchers.IO) {
        val json = httpGetText(NBP_EUR_RATE_URL) ?: return@withContext null
        runCatching {
            nbpAdapter.fromJson(json)?.rates?.firstOrNull()?.mid?.takeIf { it in 2.5..8.0 }
        }.getOrNull()
    }

    /**
     * Fetches historical official NBP EUR/PLN Table A rates for [startDate]..[endDate] (yyyy-MM-dd),
     * automatically chunked into 90-day windows to respect NBP API limits.
     */
    suspend fun fetchHistoricalEurPlnRates(
        startDate: String,
        endDate: String
    ): Map<String, Double> = withContext(Dispatchers.IO) {
        val start = runCatching { java.time.LocalDate.parse(startDate) }.getOrNull() ?: return@withContext emptyMap()
        val end = runCatching { java.time.LocalDate.parse(endDate) }.getOrNull() ?: return@withContext emptyMap()
        if (start.isAfter(end)) return@withContext emptyMap()

        val result = java.util.TreeMap<String, Double>()
        var cursor = start
        while (!cursor.isAfter(end)) {
            val windowEnd = minOf(cursor.plusDays(89), end)
            val url = "https://api.nbp.pl/api/exchangerates/rates/a/eur/$cursor/$windowEnd/?format=json"
            val json = httpGetText(url)
            if (json != null) {
                runCatching {
                    val ratesArr = org.json.JSONObject(json).optJSONArray("rates")
                    if (ratesArr != null) {
                        for (i in 0 until ratesArr.length()) {
                            val item = ratesArr.optJSONObject(i) ?: continue
                            val dateKey = item.optString("effectiveDate", "").trim()
                            val mid = item.optDouble("mid", Double.NaN)
                            if (dateKey.length == 10 && !mid.isNaN() && mid in 2.5..8.0) {
                                result[dateKey] = mid
                            }
                        }
                    }
                }
            }
            cursor = windowEnd.plusDays(1)
        }
        result
    }

    /**
     * Checks via HTTP HEAD whether the Cardmarket price guide file has changed since [lastKnownTag].
     * Returns the new ETag / Last-Modified tag if newer (or unknown), or null if definitely unchanged.
     */
    suspend fun checkRemoteVersionTag(): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(CARDMARKET_PRICE_GUIDE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "PokeVault-Android/1.0")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val etag = conn.getHeaderField("ETag")?.trim()?.trim('"')
            val lastMod = conn.getHeaderField("Last-Modified")?.trim()
            listOfNotNull(etag?.takeIf { it.isNotEmpty() }, lastMod?.takeIf { it.isNotEmpty() })
                .joinToString("|")
                .takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Downloads and streams [CARDMARKET_PRICE_GUIDE_URL], returning prices only for [targetProductIds].
     * If [lastKnownTag] is provided and matches the server's ETag/Last-Modified (and [forceDownload] is false),
     * skips downloading and returns [CardmarketPriceGuideResult.notModified] = true.
     */
    suspend fun fetchPriceGuide(
        targetProductIds: Set<Long>,
        lastKnownTag: String? = null,
        forceDownload: Boolean = false
    ): CardmarketPriceGuideResult? = withContext(Dispatchers.IO) {
        if (targetProductIds.isEmpty()) {
            return@withContext CardmarketPriceGuideResult(
                createdAt = null,
                remoteVersionTag = lastKnownTag,
                notModified = true
            )
        }

        if (!forceDownload && !lastKnownTag.isNullOrBlank()) {
            val currentTag = checkRemoteVersionTag()
            if (currentTag != null && currentTag == lastKnownTag) {
                val parsedMs = extractLastModifiedMillisFromTag(currentTag)
                return@withContext CardmarketPriceGuideResult(
                    createdAt = null,
                    remoteVersionTag = currentTag,
                    remoteUpdatedAtMillis = parsedMs,
                    notModified = true
                )
            }
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(CARDMARKET_PRICE_GUIDE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 30000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "PokeVault-Android/1.0")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val etag = conn.getHeaderField("ETag")?.trim()?.trim('"')
            val lastMod = conn.getHeaderField("Last-Modified")?.trim()
            val lastModMs = conn.getHeaderFieldDate("Last-Modified", 0L).takeIf { it > 0L }
            val versionTag = listOfNotNull(etag?.takeIf { it.isNotEmpty() }, lastMod?.takeIf { it.isNotEmpty() })
                .joinToString("|")
                .takeIf { it.isNotEmpty() }

            conn.inputStream.use { stream ->
                val parsed = parsePriceGuideStream(stream, targetProductIds)
                val createdAtMs = parseCreatedAtMillis(parsed.createdAt)
                parsed.copy(
                    remoteVersionTag = versionTag ?: parsed.createdAt,
                    remoteUpdatedAtMillis = lastModMs ?: createdAtMs
                )
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun httpGetText(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6500
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "PokeVault-Android/1.0")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                reader.readText()
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        const val CARDMARKET_PRICE_GUIDE_URL =
            "https://downloads.s3.cardmarket.com/productCatalog/priceGuide/price_guide_6.json"
        private const val NBP_EUR_RATE_URL =
            "https://api.nbp.pl/api/exchangerates/rates/a/eur/?format=json"

        /**
         * Returns the exact NBP EUR/PLN rate for [dateKey], or the most recent preceding
         * business day's rate (for weekends/holidays), or [fallbackRate] if unavailable.
         */
        fun resolveRateForDate(
            dateKey: String,
            ratesByDate: Map<String, Double>,
            fallbackRate: Double
        ): Double {
            ratesByDate[dateKey]?.let { return it }
            if (ratesByDate is java.util.NavigableMap<String, Double>) {
                ratesByDate.floorEntry(dateKey)?.value?.let { return it }
            }
            val bestKey = ratesByDate.keys.filter { it <= dateKey }.maxOrNull()
            return bestKey?.let { ratesByDate[it] } ?: fallbackRate
        }

        private fun parseCreatedAtMillis(raw: String?): Long? {
            if (raw.isNullOrBlank()) return null
            val clean = raw.trim()
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ssZ",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd HH:mm:ss"
            )
            for (pat in patterns) {
                val parsed = runCatching {
                    java.text.SimpleDateFormat(pat, java.util.Locale.US).apply {
                        if (pat.endsWith("'Z'")) {
                            timeZone = java.util.TimeZone.getTimeZone("UTC")
                        }
                    }.parse(clean)?.time
                }.getOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
            return null
        }

        private fun extractLastModifiedMillisFromTag(tag: String?): Long? {
            if (tag.isNullOrBlank()) return null
            val parts = tag.split('|')
            for (part in parts) {
                val clean = part.trim()
                val httpDate = runCatching {
                    java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
                        .parse(clean)?.time
                }.getOrNull()
                if (httpDate != null && httpDate > 0L) return httpDate
                val created = parseCreatedAtMillis(clean)
                if (created != null && created > 0L) return created
            }
            return null
        }

        internal fun parsePriceGuideStream(
            inputStream: InputStream,
            targetProductIds: Set<Long>
        ): CardmarketPriceGuideResult {
            var createdAt: String? = null
            val matched = HashMap<Long, CardmarketPriceEntry>(minOf(targetProductIds.size, 4096))

            JsonReader.of(inputStream.source().buffer()).use { reader ->
                reader.isLenient = true
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "createdAt" -> {
                            createdAt = if (reader.peek() == JsonReader.Token.NULL) {
                                reader.nextNull<Unit>()
                                null
                            } else {
                                reader.nextString()
                            }
                        }
                        "priceGuides" -> {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                val entry = readSinglePriceEntry(reader, targetProductIds)
                                if (entry != null && entry.hasAnyPrice) {
                                    matched[entry.idProduct] = entry
                                }
                            }
                            reader.endArray()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }

            return CardmarketPriceGuideResult(
                createdAt = createdAt,
                remoteVersionTag = createdAt,
                notModified = false,
                pricesByProductId = matched
            )
        }

        private fun readSinglePriceEntry(
            reader: JsonReader,
            targetProductIds: Set<Long>
        ): CardmarketPriceEntry? {
            var idProduct: Long = -1L
            var avg: Double? = null
            var avg7: Double? = null
            var avg30: Double? = null
            var avgHolo: Double? = null

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "idProduct" -> idProduct = readNullableLong(reader) ?: -1L
                    "avg" -> avg = readNullableDouble(reader)
                    "avg7" -> avg7 = readNullableDouble(reader)
                    "avg30" -> avg30 = readNullableDouble(reader)
                    "avg-holo" -> avgHolo = readNullableDouble(reader)
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            if (idProduct <= 0L || idProduct !in targetProductIds) return null

            val resolvedAvg = avg?.takeIf { it > 0.0 } ?: avg7?.takeIf { it > 0.0 } ?: avg30?.takeIf { it > 0.0 }
            val resolvedAvgHolo = avgHolo?.takeIf { it > 0.0 }

            return CardmarketPriceEntry(
                idProduct = idProduct,
                trendEur = null,
                trendHoloEur = null,
                avg7Eur = resolvedAvg,
                avgHoloEur = resolvedAvgHolo,
                lowEur = null,
                lowHoloEur = null
            )
        }

        private fun readNullableDouble(reader: JsonReader): Double? {
            return if (reader.peek() == JsonReader.Token.NULL) {
                reader.nextNull<Unit>()
                null
            } else {
                runCatching { reader.nextDouble() }.getOrNull()
            }
        }

        private fun readNullableLong(reader: JsonReader): Long? {
            return if (reader.peek() == JsonReader.Token.NULL) {
                reader.nextNull<Unit>()
                null
            } else {
                runCatching { reader.nextLong() }.getOrNull()
            }
        }
    }
}
