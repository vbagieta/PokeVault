package com.example.data.remote

import com.squareup.moshi.JsonReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

data class CardmarketHistoryIndex(
    val updatedAt: String,
    val fields: List<String>,
    val dates: List<String>
)

data class CardmarketHistoryDayEntry(
    val idProduct: Long,
    val avgEur: Double?,
    val avgHoloEur: Double?
) {
    val hasAnyPrice: Boolean
        get() = (avgEur != null && avgEur > 0.0) || (avgHoloEur != null && avgHoloEur > 0.0)
}

data class CardmarketHistoryDayResult(
    val date: String,
    val pricesByProductId: Map<Long, CardmarketHistoryDayEntry>
)

/**
 * Streaming client for historical daily Cardmarket EUR prices hosted on GitHub Pages:
 * - Index: https://vbagieta.github.io/cradmarket-prices/history/index.json
 * - Daily gzip snapshot: https://vbagieta.github.io/cradmarket-prices/history/{YYYY-MM-DD}.json.gz
 *
 * Uses [GZIPInputStream] + Moshi [JsonReader] streaming so only entries matching
 * [targetProductIds] are kept in memory even for 70k+ product daily files.
 */
class CardmarketHistoryClient {

    suspend fun fetchIndex(): CardmarketHistoryIndex? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(HISTORY_INDEX_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "PokeVault-Android/3.3")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val json = JSONObject(body)
            val fieldsArr = json.optJSONArray("fields")
            val fields = buildList {
                if (fieldsArr != null) {
                    for (i in 0 until fieldsArr.length()) {
                        add(fieldsArr.optString(i, ""))
                    }
                }
            }
            val datesArr = json.optJSONArray("dates")
            val dates = buildList {
                if (datesArr != null) {
                    for (i in 0 until datesArr.length()) {
                        val d = datesArr.optString(i, "").trim()
                        if (d.length == 10) add(d)
                    }
                }
            }.sorted()
            CardmarketHistoryIndex(
                updatedAt = json.optString("updated_at", ""),
                fields = fields,
                dates = dates
            )
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun fetchDayPrices(
        dateKey: String,
        targetProductIds: Set<Long>
    ): CardmarketHistoryDayResult? = withContext(Dispatchers.IO) {
        if (targetProductIds.isEmpty() || dateKey.length != 10) return@withContext null
        var conn: HttpURLConnection? = null
        try {
            val url = "$HISTORY_BASE_URL/$dateKey.json.gz"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 25000
                setRequestProperty("Accept", "application/gzip, application/octet-stream, */*")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "PokeVault-Android/3.3")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            GZIPInputStream(conn.inputStream.buffered(16 * 1024)).use { gzStream ->
                parseDayJsonStream(dateKey, gzStream, targetProductIds)
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        const val HISTORY_BASE_URL = "https://vbagieta.github.io/cradmarket-prices/history"
        const val HISTORY_INDEX_URL = "$HISTORY_BASE_URL/index.json"

        internal fun parseDayJsonStream(
            fallbackDate: String,
            inputStream: InputStream,
            targetProductIds: Set<Long>
        ): CardmarketHistoryDayResult {
            var date = fallbackDate
            var avgIdx = 0
            var avg7Idx = 1
            var avg30Idx = 2
            var avgHoloIdx = 3
            val matched = HashMap<Long, CardmarketHistoryDayEntry>(minOf(targetProductIds.size, 2048))

            JsonReader.of(inputStream.source().buffer()).use { reader ->
                reader.isLenient = true
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "date" -> {
                            if (reader.peek() == JsonReader.Token.STRING) {
                                date = reader.nextString().trim().ifEmpty { fallbackDate }
                            } else {
                                reader.skipValue()
                            }
                        }
                        "fields" -> {
                            val fieldList = ArrayList<String>(4)
                            reader.beginArray()
                            while (reader.hasNext()) {
                                fieldList.add(if (reader.peek() == JsonReader.Token.STRING) reader.nextString() else "")
                            }
                            reader.endArray()
                            if (fieldList.isNotEmpty()) {
                                avgIdx = fieldList.indexOf("avg")
                                avg7Idx = fieldList.indexOf("avg7")
                                avg30Idx = fieldList.indexOf("avg30")
                                avgHoloIdx = fieldList.indexOf("avg-holo")
                            }
                        }
                        "prices" -> {
                            reader.beginObject()
                            while (reader.hasNext()) {
                                val keyStr = reader.nextName()
                                val pid = keyStr.toLongOrNull()
                                if (pid == null || pid !in targetProductIds) {
                                    reader.skipValue()
                                    continue
                                }
                                var avg: Double? = null
                                var avg7: Double? = null
                                var avg30: Double? = null
                                var avgHolo: Double? = null
                                var i = 0
                                reader.beginArray()
                                while (reader.hasNext()) {
                                    val v = if (reader.peek() == JsonReader.Token.NULL) {
                                        reader.nextNull<Unit>()
                                        null
                                    } else {
                                        runCatching { reader.nextDouble() }.getOrNull()?.takeIf { it > 0.0 }
                                    }
                                    when (i) {
                                        avgIdx -> avg = v
                                        avg7Idx -> avg7 = v
                                        avg30Idx -> avg30 = v
                                        avgHoloIdx -> avgHolo = v
                                    }
                                    i++
                                }
                                reader.endArray()
                                val resolvedAvg = avg ?: avg7 ?: avg30
                                val entry = CardmarketHistoryDayEntry(
                                    idProduct = pid,
                                    avgEur = resolvedAvg,
                                    avgHoloEur = avgHolo
                                )
                                if (entry.hasAnyPrice) {
                                    matched[pid] = entry
                                }
                            }
                            reader.endObject()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }

            return CardmarketHistoryDayResult(
                date = date,
                pricesByProductId = matched
            )
        }
    }
}
