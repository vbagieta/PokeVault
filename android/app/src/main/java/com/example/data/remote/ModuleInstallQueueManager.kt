package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.example.data.repository.PokeVaultRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.ArrayDeque

data class ModuleInstallTask(
    val era: RemoteEraDto,
    val pendingParts: List<RemoteEraPartDto>
)

data class ModuleInstallQueueState(
    val activeEraId: String? = null,
    val queuedEraIds: Set<String> = emptySet(),
    val progress: Float = 0f,
    val statusText: String? = null,
    val lastEventMessage: String? = null,
    val lastError: String? = null
) {
    val isBusy: Boolean get() = activeEraId != null || queuedEraIds.isNotEmpty()
}

/**
 * App-scoped background download & install queue for card modules.
 * Uses [ModuleInstallForegroundService] so downloads and Room imports continue reliably
 * after leaving Settings or minimizing the app, with throttled live % notification updates.
 */
object ModuleInstallQueueManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueLock = Any()
    private val pendingQueue = ArrayDeque<ModuleInstallTask>()
    private var workerRunning = false

    private val _state = MutableStateFlow(ModuleInstallQueueState())
    val state: StateFlow<ModuleInstallQueueState> = _state.asStateFlow()

    fun enqueue(
        context: Context,
        repository: PokeVaultRepository,
        catalogManager: RemoteCatalogManager,
        era: RemoteEraDto,
        pendingParts: List<RemoteEraPartDto>
    ) {
        if (pendingParts.isEmpty()) return
        val appCtx = context.applicationContext
        val startWorker: Boolean
        synchronized(queueLock) {
            if (_state.value.activeEraId == era.id || pendingQueue.any { it.era.id == era.id }) {
                return
            }
            pendingQueue.addLast(ModuleInstallTask(era = era, pendingParts = pendingParts))
            _state.value = _state.value.copy(
                queuedEraIds = pendingQueue.map { it.era.id }.toSet(),
                lastError = null
            )
            startWorker = !workerRunning
            if (startWorker) workerRunning = true
        }
        if (startWorker) {
            ModuleInstallForegroundService.start(
                context = appCtx,
                eraName = era.name,
                queuedRemaining = (pendingQueue.size - 1).coerceAtLeast(0),
                progress = 0f,
                statusText = "Przygotowanie…"
            )
            scope.launch {
                runWorker(appCtx, repository, catalogManager)
            }
        }
    }

    private suspend fun runWorker(
        appCtx: Context,
        repository: PokeVaultRepository,
        catalogManager: RemoteCatalogManager
    ) {
        try {
            while (true) {
                val task: ModuleInstallTask
                val remainingCount: Int
                synchronized(queueLock) {
                    val next = pendingQueue.pollFirst()
                    if (next == null) {
                        workerRunning = false
                        _state.value = _state.value.copy(
                            activeEraId = null,
                            queuedEraIds = emptySet(),
                            progress = 0f,
                            statusText = null
                        )
                        ModuleInstallForegroundService.stop(appCtx)
                        return
                    }
                    task = next
                    remainingCount = pendingQueue.size
                    _state.value = _state.value.copy(
                        activeEraId = task.era.id,
                        queuedEraIds = pendingQueue.map { it.era.id }.toSet(),
                        progress = 0f,
                        statusText = "Przygotowanie…"
                    )
                }

                val era = task.era
                val pendingParts = task.pendingParts
                val totalBytes = pendingParts.sumOf { it.sizeBytes }.coerceAtLeast(1L)
                var completedBytes = 0L
                var installedCount = 0
                var failedError: String? = null
                var lastNotifiedPct = -1
                var lastNotifiedAtMs = 0L

                for ((idx, part) in pendingParts.withIndex()) {
                    val partNum = idx + 1
                    val partCount = pendingParts.size
                    val partLabel = if (partCount > 1) " ($partNum/$partCount)" else ""
                    val baseProgress = (completedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    val startPct = (baseProgress * 100f).toInt()
                    val startMsg = "Pobieranie$partLabel… $startPct%"
                    _state.value = _state.value.copy(
                        progress = baseProgress,
                        statusText = startMsg
                    )
                    lastNotifiedPct = startPct
                    lastNotifiedAtMs = SystemClock.elapsedRealtime()
                    VaultNotifications.postModuleProgressSilent(
                        context = appCtx,
                        eraName = era.name,
                        queuedRemaining = remainingCount,
                        progress = baseProgress,
                        statusText = startMsg
                    )

                    val dlResult = catalogManager.downloadPartToCache(
                        context = appCtx,
                        part = part,
                        onProgress = { downloaded, partTotal ->
                            val effectivePartTotal = if (partTotal > 0L) partTotal else part.sizeBytes.coerceAtLeast(1L)
                            val clampedDownloaded = downloaded.coerceIn(0L, effectivePartTotal)
                            val overall = ((completedBytes + clampedDownloaded).toFloat() / totalBytes.toFloat())
                                .coerceIn(0f, 0.95f)
                            val pct = (overall * 100f).toInt()
                            val msg = "Pobieranie$partLabel… $pct%"
                            _state.value = _state.value.copy(
                                progress = overall,
                                statusText = msg
                            )
                            val now = SystemClock.elapsedRealtime()
                            if (pct != lastNotifiedPct && (now - lastNotifiedAtMs >= 350L || pct >= 95)) {
                                lastNotifiedPct = pct
                                lastNotifiedAtMs = now
                                val curQueued = synchronized(queueLock) { pendingQueue.size }
                                VaultNotifications.postModuleProgressSilent(
                                    context = appCtx,
                                    eraName = era.name,
                                    queuedRemaining = curQueued,
                                    progress = overall,
                                    statusText = msg
                                )
                            }
                        }
                    )

                    val zipFile = dlResult.getOrNull()
                    if (zipFile == null) {
                        failedError = dlResult.exceptionOrNull()?.localizedMessage ?: "Błąd pobierania ${part.file}"
                        break
                    }

                    try {
                        val importProgress = ((completedBytes + part.sizeBytes).toFloat() / totalBytes.toFloat())
                            .coerceIn(0f, 0.99f)
                        val importPct = (importProgress * 100f).toInt()
                        val importMsg = "Importowanie$partLabel… $importPct%"
                        _state.value = _state.value.copy(
                            progress = importProgress,
                            statusText = importMsg
                        )
                        val curQueued = synchronized(queueLock) { pendingQueue.size }
                        lastNotifiedPct = importPct
                        lastNotifiedAtMs = SystemClock.elapsedRealtime()
                        VaultNotifications.postModuleProgressSilent(
                            context = appCtx,
                            eraName = era.name,
                            queuedRemaining = curQueued,
                            progress = importProgress,
                            statusText = importMsg
                        )
                        val importResult = repository.importModuleZip(
                            context = appCtx,
                            uri = Uri.fromFile(zipFile),
                            sha256 = part.sha256,
                            syncPricesAfter = false
                        )
                        if (importResult.isFailure) {
                            failedError = importResult.exceptionOrNull()?.localizedMessage
                                ?: "Błąd importu ${part.file}"
                            break
                        }
                        completedBytes += part.sizeBytes
                        installedCount++
                    } finally {
                        zipFile.delete()
                    }
                }

                if (failedError != null) {
                    VaultNotifications.postError(
                        context = appCtx,
                        title = "Błąd instalacji: ${era.name}",
                        message = failedError,
                        notificationId = VaultNotifications.NOTIF_ID_MODULE_ERROR
                    )
                    _state.value = _state.value.copy(
                        lastError = failedError,
                        lastEventMessage = "Błąd instalacji ${era.name}: $failedError"
                    )
                } else {
                    _state.value = _state.value.copy(
                        progress = 0.99f,
                        statusText = "Aktualizowanie cen…"
                    )
                    repository.syncCollectionPricesAndRecordSnapshot(forceAll = true)
                    _state.value = _state.value.copy(
                        lastEventMessage = "Zainstalowano erę ${era.name} ($installedCount/${pendingParts.size} części)."
                    )
                }
            }
        } catch (t: Throwable) {
            synchronized(queueLock) {
                workerRunning = false
                pendingQueue.clear()
            }
            ModuleInstallForegroundService.stop(appCtx)
            VaultNotifications.postError(
                context = appCtx,
                title = "Błąd kolejki instalacji modułów",
                message = t.localizedMessage ?: t.javaClass.simpleName,
                notificationId = VaultNotifications.NOTIF_ID_MODULE_ERROR
            )
            _state.value = _state.value.copy(
                activeEraId = null,
                queuedEraIds = emptySet(),
                progress = 0f,
                statusText = null,
                lastError = t.localizedMessage ?: t.javaClass.simpleName
            )
        }
    }
}
