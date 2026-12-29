package com.example.data.remote

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import coil.imageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

const val REMOTE_TCGPLAYER_IDS_URL = "https://vbagieta.github.io/pokevault-assets/tcgplayer_ids.json"
private const val TCGPLAYER_HIRES_URL_TEMPLATE = "https://tcgplayer-cdn.tcgplayer.com/product/%d_in_1000x1000.jpg"
private const val MIN_VALID_IMAGE_BYTES = 2048L
private const val MAX_DOWNLOAD_ATTEMPTS = 3
private const val MAX_CONCURRENT_DOWNLOADS = 2
private const val HIRES_ERROR_NOTIFICATION_ID = 4812

data class HiResFailure(
    val itemId: String,
    val tcgplayerId: Long?,
    val reason: String
)

data class HiResImagesState(
    val cardFileUris: Map<String, String> = emptyMap(),
    val sealedFileUris: Map<String, String> = emptyMap(),
    val totalBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val progressMessage: String? = null,
    val lastFailures: List<HiResFailure> = emptyList()
) {
    val totalCount: Int get() = cardFileUris.size + sealedFileUris.size
}

data class HiResDownloadSummary(
    val downloaded: Int,
    val alreadyPresent: Int,
    val unmapped: Int,
    val failed: Int,
    val totalCollectionItems: Int,
    val failureDetails: List<HiResFailure> = emptyList()
)

private sealed class SingleDownloadResult {
    data class Success(val sha256: String) : SingleDownloadResult()
    data object SkippedUnchangedDismissed : SingleDownloadResult()
    data class Failure(val reason: String, val retryable: Boolean) : SingleDownloadResult()
}

private data class TcgplayerIdMapping(
    val cards: Map<String, Long>,
    val sealed: Map<String, Long>,
    val flat: Map<String, Long>
) {
    fun resolveCard(cardId: String): Long? {
        val trimmed = cardId.trim()
        val lower = trimmed.lowercase()
        cards[trimmed]?.let { return it }
        flat[trimmed]?.let { return it }
        cards[lower]?.let { return it }
        flat[lower]?.let { return it }
        // Handle module-prefixed IDs such as ME_JP_M2A__M2A-228 or setId|M2A-228
        val afterDoubleUnderscore = trimmed.substringAfterLast("__", missingDelimiterValue = "")
        if (afterDoubleUnderscore.isNotEmpty()) {
            cards[afterDoubleUnderscore]?.let { return it }
            flat[afterDoubleUnderscore]?.let { return it }
            cards[afterDoubleUnderscore.lowercase()]?.let { return it }
            flat[afterDoubleUnderscore.lowercase()]?.let { return it }
        }
        val afterPipe = trimmed.substringAfter('|', missingDelimiterValue = "")
        if (afterPipe.isNotEmpty()) {
            cards[afterPipe]?.let { return it }
            cards[afterPipe.lowercase()]?.let { return it }
        }
        val baseKey = (if (afterDoubleUnderscore.isNotEmpty()) afterDoubleUnderscore else lower).lowercase()
        val normalizedKey = baseKey.replace(Regex("""^([a-z0-9_]+-)0+(\d+)$"""), "$1$2")
        if (normalizedKey != baseKey) {
            cards[normalizedKey]?.let { return it }
            flat[normalizedKey]?.let { return it }
        }
        return null
    }

    fun resolveSealed(sealedId: String): Long? {
        val trimmed = sealedId.trim()
        val lower = trimmed.lowercase()
        sealed[trimmed]?.let { return it }
        flat[trimmed]?.let { return it }
        sealed[lower]?.let { return it }
        flat[lower]?.let { return it }
        val afterDoubleUnderscore = trimmed.substringAfterLast("__", missingDelimiterValue = "")
        if (afterDoubleUnderscore.isNotEmpty()) {
            sealed[afterDoubleUnderscore]?.let { return it }
            flat[afterDoubleUnderscore]?.let { return it }
            sealed[afterDoubleUnderscore.lowercase()]?.let { return it }
            flat[afterDoubleUnderscore.lowercase()]?.let { return it }
        }
        val afterPipe = trimmed.substringAfter('|', missingDelimiterValue = "")
        if (afterPipe.isNotEmpty()) {
            sealed[afterPipe]?.let { return it }
            sealed[afterPipe.lowercase()]?.let { return it }
        }
        return null
    }
}

object HiResImageManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(HiResImagesState())
    val state: StateFlow<HiResImagesState> = _state.asStateFlow()

    private val _gyroCardTiltEnabled = MutableStateFlow(false)
    val gyroCardTiltEnabled: StateFlow<Boolean> = _gyroCardTiltEnabled.asStateFlow()

    fun setGyroCardTiltEnabled(enabled: Boolean) {
        _gyroCardTiltEnabled.value = enabled
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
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

    private data class HiResIndexData(
        val cards: MutableMap<String, String> = LinkedHashMap(),
        val sealed: MutableMap<String, String> = LinkedHashMap(),
        val sha256ById: MutableMap<String, String> = LinkedHashMap(),
        val dismissedSha256ById: MutableMap<String, String> = LinkedHashMap()
    )

    private fun writeIndex(context: Context, index: HiResIndexData) {
        val root = rootDir(context).apply { mkdirs() }
        val obj = JSONObject().apply {
            put("cards", JSONObject(index.cards))
            put("sealed", JSONObject(index.sealed))
            put("sha256", JSONObject(index.sha256ById))
            put("dismissed_sha256", JSONObject(index.dismissedSha256ById))
        }
        val tmp = File(root, "index.json.tmp")
        val target = indexFile(context)
        tmp.writeText(obj.toString())
        if (!tmp.renameTo(target)) {
            target.writeText(obj.toString())
            tmp.delete()
        }
    }

    private fun readIndexData(context: Context): HiResIndexData {
        val data = HiResIndexData()
        val idxFile = indexFile(context)
        if (!idxFile.exists()) return data
        runCatching {
            val json = JSONObject(idxFile.readText())
            json.optJSONObject("cards")?.let { o ->
                val it = o.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = o.optString(k)
                    if (v.isNotBlank() && File(rootDir(context), v).exists()) {
                        data.cards[k] = v
                    }
                }
            }
            json.optJSONObject("sealed")?.let { o ->
                val it = o.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = o.optString(k)
                    if (v.isNotBlank() && File(rootDir(context), v).exists()) {
                        data.sealed[k] = v
                    }
                }
            }
            json.optJSONObject("sha256")?.let { o ->
                val it = o.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = o.optString(k)
                    if (v.isNotBlank()) data.sha256ById[k] = v
                }
            }
            json.optJSONObject("dismissed_sha256")?.let { o ->
                val it = o.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = o.optString(k)
                    if (v.isNotBlank()) data.dismissedSha256ById[k] = v
                }
            }
        }
        return data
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
        val uniqueCards = ownedCardIds.distinct().filter {
            it.isNotBlank() && !it.startsWith("custom_", ignoreCase = true)
        }
        val uniqueSealed = ownedSealedIds.distinct().filter {
            it.isNotBlank() && !it.startsWith("custom_", ignoreCase = true)
        }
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
            progressMessage = "Pobieranie mapowania TCGplayer…",
            lastFailures = emptyList()
        )

        val indexData = readIndexData(appCtx)
        val cardRelPaths = indexData.cards
        val sealedRelPaths = indexData.sealed
        val indexLock = Any()
        var dirtySinceFlush = 0

        try {
            val mapping = fetchMapping(mappingUrl)
            cardsDir(appCtx).mkdirs()
            sealedDir(appCtx).mkdirs()

            data class DownloadTask(
                val isSealed: Boolean,
                val itemId: String,
                val tcgplayerId: Long
            )

            var alreadyPresent = 0
            var unmapped = 0
            val unmappedIds = ArrayList<String>()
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
                    unmappedIds.add(cardId)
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
                    unmappedIds.add(sealedId)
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

            val semaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)
            val completedCounter = AtomicInteger(0)
            val downloadedCounter = AtomicInteger(0)
            val failedCounter = AtomicInteger(0)
            val failures = Collections.synchronizedList(ArrayList<HiResFailure>())

            coroutineScope {
                tasks.map { task ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val subDir = if (task.isSealed) "sealed" else "cards"
                            val fileName = "${safeFileKey(task.itemId)}.jpg"
                            val relPath = "$subDir/$fileName"
                            val targetFile = File(rootDir(appCtx), relPath)
                            val dismissedHash = synchronized(indexLock) { indexData.dismissedSha256ById[task.itemId] }
                            val outcome = downloadSingleImageWithRetry(task.tcgplayerId, targetFile, dismissedHash)
                            when (outcome) {
                                is SingleDownloadResult.Success -> {
                                    downloadedCounter.incrementAndGet()
                                    synchronized(indexLock) {
                                        if (task.isSealed) {
                                            sealedRelPaths[task.itemId] = relPath
                                        } else {
                                            cardRelPaths[task.itemId] = relPath
                                        }
                                        indexData.sha256ById[task.itemId] = outcome.sha256
                                        indexData.dismissedSha256ById.remove(task.itemId)
                                        dirtySinceFlush++
                                        if (dirtySinceFlush >= 3) {
                                            runCatching { writeIndex(appCtx, indexData) }
                                            dirtySinceFlush = 0
                                        }
                                    }
                                }
                                SingleDownloadResult.SkippedUnchangedDismissed -> {
                                    // User explicitly deleted this hi-res image and the remote SHA-256 hasn't changed
                                }
                                is SingleDownloadResult.Failure -> {
                                    failedCounter.incrementAndGet()
                                    failures.add(
                                        HiResFailure(
                                            itemId = task.itemId,
                                            tcgplayerId = task.tcgplayerId,
                                            reason = outcome.reason
                                        )
                                    )
                                }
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

            synchronized(indexLock) {
                runCatching { writeIndex(appCtx, indexData) }
                dirtySinceFlush = 0
            }
            reloadFromDisk(appCtx)
            runCatching { appCtx.imageLoader.memoryCache?.clear() }

            val failureList = failures.toMutableList()
            if (unmappedIds.isNotEmpty()) {
                unmappedIds.forEach { uid ->
                    failureList.add(
                        HiResFailure(
                            itemId = uid,
                            tcgplayerId = null,
                            reason = "Brak ID w tcgplayer_ids.json"
                        )
                    )
                }
            }
            _state.value = _state.value.copy(lastFailures = failureList)
            if (failureList.isNotEmpty()) {
                postFailureNotificationIfPermitted(appCtx, failureList)
            }

            Result.success(
                HiResDownloadSummary(
                    downloaded = downloadedCounter.get(),
                    alreadyPresent = alreadyPresent,
                    unmapped = unmapped,
                    failed = failedCounter.get(),
                    totalCollectionItems = totalItems,
                    failureDetails = failureList
                )
            )
        } catch (t: Throwable) {
            val mappingFailure = HiResFailure(
                itemId = "tcgplayer_ids.json",
                tcgplayerId = null,
                reason = t.localizedMessage ?: t.javaClass.simpleName
            )
            _state.value = _state.value.copy(lastFailures = listOf(mappingFailure))
            postFailureNotificationIfPermitted(appCtx, listOf(mappingFailure))
            Result.failure(t)
        } finally {
            synchronized(indexLock) {
                if (dirtySinceFlush > 0) {
                    runCatching { writeIndex(appCtx, indexData) }
                }
            }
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
        val indexData = readIndexData(appCtx)
        val map = if (isSealed) indexData.sealed else indexData.cards
        val relPath = map.remove(itemId) ?: return@withContext false
        val targetFile = File(rootDir(appCtx), relPath)
        val existingSha = indexData.sha256ById[itemId] ?: if (targetFile.exists()) computeFileSha256(targetFile) else null
        if (!existingSha.isNullOrBlank()) {
            indexData.dismissedSha256ById[itemId] = existingSha
        }
        indexData.sha256ById.remove(itemId)
        if (targetFile.exists()) {
            targetFile.delete()
        }
        writeIndex(appCtx, indexData)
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

    suspend fun clearAllSha256(context: Context): Int = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val indexData = readIndexData(appCtx)
        val cleared = indexData.sha256ById.size + indexData.dismissedSha256ById.size
        indexData.sha256ById.clear()
        indexData.dismissedSha256ById.clear()
        writeIndex(appCtx, indexData)
        cleared
    }

    private fun fetchMapping(url: String): TcgplayerIdMapping {
        val sep = if (url.contains('?')) '&' else '?'
        val freshUrl = "$url${sep}t=${System.currentTimeMillis()}"
        val req = Request.Builder()
            .url(freshUrl)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache, no-store")
            .header("Pragma", "no-cache")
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

    private suspend fun downloadSingleImageWithRetry(
        tcgplayerId: Long,
        targetFile: File,
        dismissedSha256: String? = null
    ): SingleDownloadResult {
        var lastFailure = SingleDownloadResult.Failure("Nieznany błąd pobierania", retryable = false)
        for (attempt in 1..MAX_DOWNLOAD_ATTEMPTS) {
            when (val result = downloadSingleImageOnce(tcgplayerId, targetFile, dismissedSha256)) {
                is SingleDownloadResult.Success,
                SingleDownloadResult.SkippedUnchangedDismissed -> return result
                is SingleDownloadResult.Failure -> {
                    lastFailure = result
                    if (!result.retryable || attempt == MAX_DOWNLOAD_ATTEMPTS) {
                        return result
                    }
                    delay(if (attempt == 1) 500L else 1200L)
                }
            }
        }
        return lastFailure
    }

    private fun downloadSingleImageOnce(
        tcgplayerId: Long,
        targetFile: File,
        dismissedSha256: String? = null
    ): SingleDownloadResult {
        val url = String.format(java.util.Locale.US, TCGPLAYER_HIRES_URL_TEMPLATE, tcgplayerId)
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android) PokeVault/3.1")
                .header("Accept", "image/webp,image/jpeg,image/*,*/*;q=0.8")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val retryable = resp.code == 408 || resp.code == 429 || resp.code >= 500
                    return SingleDownloadResult.Failure("HTTP ${resp.code}", retryable = retryable)
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.isNotEmpty() && !contentType.startsWith("image/")) {
                    return SingleDownloadResult.Failure(
                        "Nieprawidłowy typ odpowiedzi ($contentType)",
                        retryable = false
                    )
                }
                val body = resp.body ?: return SingleDownloadResult.Failure(
                    "Pusta odpowiedź serwera",
                    retryable = true
                )
                var totalRead = 0L
                val sha256Digest = MessageDigest.getInstance("SHA-256")
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            sha256Digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                            totalRead += read
                        }
                    }
                }
                if (totalRead < MIN_VALID_IMAGE_BYTES) {
                    tmpFile.delete()
                    return SingleDownloadResult.Failure(
                        "Plik za mały (${totalRead} B)",
                        retryable = true
                    )
                }
                val downloadedSha = sha256Digest.digest().joinToString("") { "%02x".format(it) }
                if (!dismissedSha256.isNullOrBlank() && dismissedSha256.equals(downloadedSha, ignoreCase = true)) {
                    tmpFile.delete()
                    return SingleDownloadResult.SkippedUnchangedDismissed
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                SingleDownloadResult.Success(sha256 = downloadedSha)
            }
        } catch (t: Throwable) {
            tmpFile.delete()
            val shortMsg = t.localizedMessage?.take(80)?.takeIf { it.isNotBlank() }
            val reason = if (shortMsg != null) "${t.javaClass.simpleName}: $shortMsg" else t.javaClass.simpleName
            SingleDownloadResult.Failure(reason = reason, retryable = true)
        }
    }

    private fun computeFileSha256(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun postFailureNotificationIfPermitted(context: Context, failures: List<HiResFailure>) {
        if (failures.isEmpty()) return
        val previewLines = failures.take(6).joinToString("\n") { f ->
            val idLabel = if (f.tcgplayerId != null) "${f.itemId} (${f.tcgplayerId})" else f.itemId
            "• $idLabel: ${f.reason}"
        }
        val extraSuffix = if (failures.size > 6) "\n…i ${failures.size - 6} więcej" else ""
        val bodyText = previewLines + extraSuffix
        val title = if (failures.size == 1) {
            "Nie udało się pobrać 1 grafiki hi-res"
        } else {
            "Nie udało się pobrać ${failures.size} grafik hi-res"
        }
        VaultNotifications.postError(
            context = context,
            title = title,
            message = bodyText,
            notificationId = HIRES_ERROR_NOTIFICATION_ID
        )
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
