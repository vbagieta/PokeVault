package com.example.data.remote

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

const val REMOTE_CATALOG_MANIFEST_URL = "https://vbagieta.github.io/pokevault-assets/manifest.json"

@JsonClass(generateAdapter = true)
data class RemoteEraCatalogDto(
    val schemaVersion: String = "1.0.0",
    val generatedAt: String = "",
    val baseUrl: String = "",
    val eras: List<RemoteEraDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemoteEraDto(
    val id: String,
    val name: String,
    val language: String = "en",
    val setsCount: Int = 0,
    val cardsTotal: Int = 0,
    val cardsMapped: Int = 0,
    val sealedTotal: Int = 0,
    val sealedMapped: Int = 0,
    val totalSizeBytes: Long = 0L,
    val parts: List<RemoteEraPartDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemoteEraPartDto(
    val id: String,
    val file: String,
    val url: String,
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val counts: RemotePartCountsDto? = null,
    val sets: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemotePartCountsDto(
    val sets: Int = 0,
    val cardsTotal: Int = 0,
    val cardsMapped: Int = 0,
    val sealedTotal: Int = 0,
    val sealedMapped: Int = 0
)

class RemoteCatalogManager(moshi: Moshi) {
    private val catalogAdapter = moshi.adapter(RemoteEraCatalogDto::class.java)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchCatalog(manifestUrl: String = REMOTE_CATALOG_MANIFEST_URL): Result<RemoteEraCatalogDto> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(manifestUrl)
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("Nie udało się pobrać katalogu (HTTP ${resp.code}).")
                    }
                    val body = resp.body?.string().orEmpty()
                    catalogAdapter.fromJson(body) ?: error("Nieprawidłowy format manifestu katalogu.")
                }
            }
        }

    suspend fun downloadPartToCache(
        context: Context,
        part: RemoteEraPartDto,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "remote_modules").apply { mkdirs() }
        val tmpFile = File(dir, "${part.file}.tmp")
        val finalFile = File(dir, part.file)
        if (tmpFile.exists()) tmpFile.delete()
        if (finalFile.exists()) finalFile.delete()

        runCatching {
            val req = Request.Builder()
                .url(part.url)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Błąd pobierania ${part.file} (HTTP ${resp.code}).")
                }
                val body = resp.body ?: error("Pusta odpowiedź serwera dla ${part.file}.")
                val expectedBytes = if (part.sizeBytes > 0L) part.sizeBytes else body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(32 * 1024)
                var downloaded = 0L
                var lastReportBytes = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (downloaded - lastReportBytes >= 128 * 1024L || downloaded == expectedBytes) {
                                lastReportBytes = downloaded
                                onProgress(downloaded, expectedBytes.coerceAtLeast(downloaded))
                            }
                        }
                        output.flush()
                    }
                }

                onProgress(downloaded, expectedBytes.coerceAtLeast(downloaded))

                val expectedHash = part.sha256.trim().lowercase()
                if (expectedHash.isNotEmpty()) {
                    val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (actualHash != expectedHash) {
                        tmpFile.delete()
                        error("Błąd integralności pliku ${part.file} (niezgodna suma SHA-256).")
                    }
                }

                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.copyTo(finalFile, overwrite = true)
                    tmpFile.delete()
                }
                finalFile
            }
        }.onFailure {
            tmpFile.delete()
            finalFile.delete()
        }
    }
}
