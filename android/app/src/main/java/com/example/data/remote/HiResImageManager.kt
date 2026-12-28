package com.example.data.remote

import android.content.Context
import coil.imageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

const val REMOTE_TCGPLAYER_IDS_URL = "https://vbagieta.github.io/pokevault-assets/tcgplayer_ids.json"
private const val TCGPLAYER_HIRES_URL_TEMPLATE = "https://tcgplayer-cdn.tcgplayer.com/product/%d_in_1000x1000.jpg"
private const val MIN_VALID_IMAGE_BYTES = 2048L

data class HiResImagesState(
    val cardFileUris: Map<String, String> = emptyMap(),
    val sealedFileUris: Map<String, String> = emptyMap(),
    val totalBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val progressMessage: String? = null
) {
    val totalCount: Int get() = cardFileUris.size + sealedFileUris.size
}

data class HiResDownloadSummary(
    val downloaded: Int,
    val alreadyPresent: Int,
    val unmapped: Int,
    val failed: Int,
    val totalCollectionItems: Int
)

private data class TcgplayerIdMapping(
    val cards: Map<String, Long>,
    val sealed: Map<String, Long>,
    val flat: Map<String, Long>
) {
    fun resolveCard(cardId: String): Long? {
        return cards[cardId]
            ?: flat[cardId]
            ?: cards[cardId.lowercase()]
            ?: flat[cardId.lowercase()]
    }

    fun resolveSealed(sealedId: String): Long? {
        return sealed[sealedId]
            ?: flat[sealedId]
            ?: sealed[sealedId.lowercase()]
            ?: flat[sealedId.lowercase()]
    }
}

object HiResImageManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(HiResImagesState())
    val state: StateFlow<HiResImagesState> = _state.asStateFlow()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun rootDir(context: Context): File = File(context.filesDir, "hires_media")
    private fun cardsDir(context: Context): File = File(rootDir(context), "cards")
    private fun sealedDir(context: Context): File = File(rootDir(context), "sealed")
    private fun indexFile(context: Context): File = File(rootDir(context), "index.json")

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            reloadFromDisk(appCtx)
        }
    }

    private suspend fun reloadFromDisk(context: Context) = withContext(Dispatchers.IO) {
        val root = rootDir(context)
        val idxFile = indexFile(context)
        if (!root.exists() || !idxFile.exists()) {
            _state.value = _state.value.copy(
                cardFileUris = emptyMap(),
                sealedFileUris = emptyMap(),
                totalBytes = 0L
            )
            return@withContext
        }
        val cardMap = LinkedHashMap<String, String>()
        val sealedMap = LinkedHashMap<String, String>()
        var bytes = 0L
        runCatching {
            val json = JSONObject(idxFile.readText())
            json.optJSONObject("cards")?.let { cardsObj ->
                val keys = cardsObj.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val rel = cardsObj.optString(id)
                    if (rel.isNotBlank()) {
                        val f = File(root, rel)
                        if (f.exists() && f.length() >= MIN_VALID_IMAGE_BYTES) {
                            cardMap[id] = f.toURI().toString()
                            bytes += f.length()
                        }
                    }
                }
            }
            json.optJSONObject("sealed")?.let { sealedObj ->
                val keys = sealedObj.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val rel = sealedObj.optString(id)
                    if (rel.isNotBlank()) {
                        val f = File(root, rel)
                        if (f.exists() && f.length() >= MIN_VALID_IMAGE_BYTES) {
                            sealedMap[id] = f.toURI().toString()
                            bytes += f.length()
                        }
                    }
                }
            }
        }
        _state.value = _state.value.copy(
            cardFileUris = cardMap,
            sealedFileUris = sealedMap,
            totalBytes = bytes
        )
    }

    private fun writeIndex(context: Context, cardRelPaths: Map<String, String>, sealedRelPaths: Map<String, String>) {
        val root = rootDir(context).apply { mkdirs() }
        val obj = JSONObject().apply {
            put("cards", JSONObject(cardRelPaths))
            put("sealed", JSONObject(sealedRelPaths))
        }
        val tmp = File(root, "index.json.tmp")
        val target = indexFile(context)
        tmp.writeText(obj.toString())
        if (!tmp.renameTo(target)) {
            target.writeText(obj.toString())
            tmp.delete()
        }
    }

    private fun readIndexRelPaths(context: Context): Pair<MutableMap<String, String>, MutableMap<String, String>> {
        val cards = LinkedHashMap<String, String>()
        val sealed = LinkedHashMap<String, String>()
        val idxFile = indexFile(context)
        if (!idxFile.exists()) return cards to sealed
        runCatching {
            val json = JSONObject(idxFile.readText())
            json.optJSONObject("cards")?.let { o ->
                val it = o.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = o.optString(k)
                    if (v.isNotBlank() && File(rootDir(context), v).exists()) {
                        cards[k] = v
                    }
                }
            }
            json.optJSONObject("sealed")?.let { o ->
                val it = o.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = o.optString(k)
                    if (v.isNotBlank() && File(rootDir(context), v).exists()) {
                        sealed[k] = v
                    }
                }
            }
        }
        return cards to sealed
    }

    suspend fun downloadForCollection(
        context: Context,
        ownedCardIds: List<String>,
        ownedSealedIds: List<String>,
        mappingUrl: String = REMOTE_TCGPLAYER_IDS_URL
    ): Result<HiResDownloadSummary> = withContext(Dispatchers.IO) {
        if (_state.value.isDownloading) {
            return@withContext Result.failure(IllegalStateException("Pobieranie grafik już trwa."))
        }
        val appCtx = context.applicationContext
        val uniqueCards = ownedCardIds.distinct().filter { it.isNotBlank() }
        val uniqueSealed = ownedSealedIds.distinct().filter { it.isNotBlank() }
        val totalItems = uniqueCards.size + uniqueSealed.size
        if (totalItems == 0) {
            return@withContext Result.success(
                HiResDownloadSummary(
                    downloaded = 0,
                    alreadyPresent = 0,
                    unmapped = 0,
                    failed = 0,
                    totalCollectionItems = 0
                )
            )
        }

        _state.value = _state.value.copy(
            isDownloading = true,
            progressCurrent = 0,
            progressTotal = totalItems,
            progressMessage = "Pobieranie mapowania TCGplayer…"
        )

        try {
            val mapping = fetchMapping(mappingUrl)
            val (cardRelPaths, sealedRelPaths) = readIndexRelPaths(appCtx)
            cardsDir(appCtx).mkdirs()
            sealedDir(appCtx).mkdirs()

            data class DownloadTask(
                val isSealed: Boolean,
                val itemId: String,
                val tcgplayerId: Long
            )

            var alreadyPresent = 0
            var unmapped = 0
            val tasks = ArrayList<DownloadTask>()

            for (cardId in uniqueCards) {
                val existingRel = cardRelPaths[cardId]
                if (existingRel != null && File(rootDir(appCtx), existingRel).length() >= MIN_VALID_IMAGE_BYTES) {
                    alreadyPresent++
                    continue
                }
                val tcgId = mapping.resolveCard(cardId)
                if (tcgId == null || tcgId <= 0L) {
                    unmapped++
                } else {
                    tasks.add(DownloadTask(isSealed = false, itemId = cardId, tcgplayerId = tcgId))
                }
            }

            for (sealedId in uniqueSealed) {
                val existingRel = sealedRelPaths[sealedId]
                if (existingRel != null && File(rootDir(appCtx), existingRel).length() >= MIN_VALID_IMAGE_BYTES) {
                    alreadyPresent++
                    continue
                }
                val tcgId = mapping.resolveSealed(sealedId)
                if (tcgId == null || tcgId <= 0L) {
                    unmapped++
                } else {
                    tasks.add(DownloadTask(isSealed = true, itemId = sealedId, tcgplayerId = tcgId))
                }
            }

            if (tasks.isEmpty()) {
                reloadFromDisk(appCtx)
                return@withContext Result.success(
                    HiResDownloadSummary(
                        downloaded = 0,
                        alreadyPresent = alreadyPresent,
                        unmapped = unmapped,
                        failed = 0,
                        totalCollectionItems = totalItems
                    )
                )
            }

            _state.value = _state.value.copy(
                progressCurrent = 0,
                progressTotal = tasks.size,
                progressMessage = "Pobieranie grafik 0 / ${tasks.size}…"
            )

            val semaphore = Semaphore(4)
            val completedCounter = AtomicInteger(0)
            val downloadedCounter = AtomicInteger(0)
            val failedCounter = AtomicInteger(0)
            val indexLock = Any()

            coroutineScope {
                tasks.map { task ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val subDir = if (task.isSealed) "sealed" else "cards"
                            val fileName = "${safeFileKey(task.itemId)}.jpg"
                            val relPath = "$subDir/$fileName"
                            val targetFile = File(rootDir(appCtx), relPath)
                            val ok = downloadSingleImage(task.tcgplayerId, targetFile)
                            if (ok) {
                                downloadedCounter.incrementAndGet()
                                synchronized(indexLock) {
                                    if (task.isSealed) {
                                        sealedRelPaths[task.itemId] = relPath
                                    } else {
                                        cardRelPaths[task.itemId] = relPath
                                    }
                                }
                            } else {
                                failedCounter.incrementAndGet()
                            }
                            val done = completedCounter.incrementAndGet()
                            _state.value = _state.value.copy(
                                progressCurrent = done,
                                progressTotal = tasks.size,
                                progressMessage = "Pobieranie grafik $done / ${tasks.size}…"
                            )
                        }
                    }
                }.awaitAll()
            }

            writeIndex(appCtx, cardRelPaths, sealedRelPaths)
            reloadFromDisk(appCtx)
            runCatching { appCtx.imageLoader.memoryCache?.clear() }

            Result.success(
                HiResDownloadSummary(
                    downloaded = downloadedCounter.get(),
                    alreadyPresent = alreadyPresent,
                    unmapped = unmapped,
                    failed = failedCounter.get(),
                    totalCollectionItems = totalItems
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            _state.value = _state.value.copy(
                isDownloading = false,
                progressCurrent = 0,
                progressTotal = 0,
                progressMessage = null
            )
        }
    }

    suspend fun deleteItem(context: Context, itemId: String, isSealed: Boolean): Boolean = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val (cardRelPaths, sealedRelPaths) = readIndexRelPaths(appCtx)
        val map = if (isSealed) sealedRelPaths else cardRelPaths
        val relPath = map.remove(itemId) ?: return@withContext false
        val targetFile = File(rootDir(appCtx), relPath)
        if (targetFile.exists()) {
            targetFile.delete()
        }
        writeIndex(appCtx, cardRelPaths, sealedRelPaths)
        reloadFromDisk(appCtx)
        runCatching { appCtx.imageLoader.memoryCache?.clear() }
        true
    }

    suspend fun deleteAll(context: Context): Int = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val previousCount = _state.value.totalCount
        val root = rootDir(appCtx)
        if (root.exists()) {
            root.deleteRecursively()
        }
        _state.value = HiResImagesState()
        runCatching { appCtx.imageLoader.memoryCache?.clear() }
        previousCount
    }

    private fun fetchMapping(url: String): TcgplayerIdMapping {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Nie udało się pobrać mapowania TCGplayer (HTTP ${resp.code}).")
            }
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) {
                error("Pusty plik mapowania TCGplayer.")
            }
            val root = JSONObject(body)
            val cards = HashMap<String, Long>()
            val sealed = HashMap<String, Long>()
            val flat = HashMap<String, Long>()

            val cardsObj = root.optJSONObject("cards")
            val sealedObj = root.optJSONObject("sealed")
            if (cardsObj != null || sealedObj != null) {
                if (cardsObj != null) {
                    val it = cardsObj.keys()
                    while (it.hasNext()) {
                        val k = it.next()
                        val v = cardsObj.optLong(k, -1L)
                        if (v > 0L) {
                            cards[k] = v
                            cards[k.lowercase()] = v
                        }
                    }
                }
                if (sealedObj != null) {
                    val it = sealedObj.keys()
                    while (it.hasNext()) {
                        val k = it.next()
                        val v = sealedObj.optLong(k, -1L)
                        if (v > 0L) {
                            sealed[k] = v
                            sealed[k.lowercase()] = v
                        }
                    }
                }
            } else {
                val it = root.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = root.optLong(k, -1L)
                    if (v > 0L) {
                        flat[k] = v
                        flat[k.lowercase()] = v
                    }
                }
            }
            return TcgplayerIdMapping(cards = cards, sealed = sealed, flat = flat)
        }
    }

    private fun downloadSingleImage(tcgplayerId: Long, targetFile: File): Boolean {
        val url = String.format(java.util.Locale.US, TCGPLAYER_HIRES_URL_TEMPLATE, tcgplayerId)
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android) PokeVault/2.8")
                .header("Accept", "image/webp,image/jpeg,image/*,*/*;q=0.8")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.isNotEmpty() && !contentType.startsWith("image/")) return false
                val body = resp.body ?: return false
                var totalRead = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            totalRead += read
                        }
                    }
                }
                if (totalRead < MIN_VALID_IMAGE_BYTES) {
                    tmpFile.delete()
                    return false
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                true
            }
        } catch (_: Throwable) {
            tmpFile.delete()
            false
        }
    }

    private fun safeFileKey(rawId: String): String {
        val sanitized = rawId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64)
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(rawId.toByteArray(Charsets.UTF_8))
            .take(6)
            .joinToString("") { "%02x".format(it) }
        return "${sanitized}_$digest"
    }
}
