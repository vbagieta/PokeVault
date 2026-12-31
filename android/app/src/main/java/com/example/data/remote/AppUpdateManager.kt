package com.example.data.remote

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionName: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long = 0L
)

data class AppUpdateState(
    val availableUpdate: AppUpdateInfo? = null,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusText: String? = null,
    val error: String? = null
)

/**
 * Checks GitHub Releases (morning & evening via [CardmarketPriceSyncJobService] and on app launch),
 * downloads the release APK on demand, launches Android's package installer via FileProvider,
 * and cleans up leftover APK files on next app startup.
 */
object AppUpdateManager {
    private const val RELEASES_LATEST_URL = "https://api.github.com/repos/vbagieta/PokeVault/releases/latest"
    private const val PREFS_NAME = "pokevault_app_update"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_AVAIL_VERSION = "avail_version"
    private const val KEY_AVAIL_URL = "avail_url"
    private const val KEY_AVAIL_NAME = "avail_name"
    private const val KEY_AVAIL_SIZE = "avail_size"
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
    private const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

    private val _state = MutableStateFlow(AppUpdateState())
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    fun initialize(context: Context) {
        cleanupDownloadedApks(context)
        val cached = readCachedUpdate(context)
        if (cached != null && isRemoteNewer(cached.versionName, BuildConfig.VERSION_NAME)) {
            _state.value = _state.value.copy(availableUpdate = cached)
        } else {
            clearCachedUpdate(context)
            _state.value = _state.value.copy(availableUpdate = null)
        }
    }

    fun cleanupDownloadedApks(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "updates")
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    if (file.name.endsWith(".apk", ignoreCase = true) || file.name.endsWith(".tmp", ignoreCase = true)) {
                        file.delete()
                    }
                }
            }
        }
    }

    suspend fun checkForUpdateIfDue(
        context: Context,
        force: Boolean = false,
        notify: Boolean = false
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastCheck = sp.getLong(KEY_LAST_CHECK_MS, 0L)
        if (!force && (now - lastCheck) < CHECK_INTERVAL_MS) {
            return@withContext Result.success(_state.value.availableUpdate)
        }

        _state.value = _state.value.copy(isChecking = true, error = null)
        try {
            val conn = (URL(RELEASES_LATEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PokeVault-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    _state.value = _state.value.copy(isChecking = false)
                    return@withContext Result.success(_state.value.availableUpdate)
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val rawTag = json.optString("tag_name", "").trim()
                val versionName = rawTag.removePrefix("v").removePrefix("V").trim()
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                var apkName = "PokeVault-$versionName-release.apk"
                var apkSize = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        val dlUrl = asset.optString("browser_download_url", "")
                        if (name.endsWith(".apk", ignoreCase = true) && dlUrl.isNotBlank()) {
                            apkUrl = dlUrl
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                sp.edit().putLong(KEY_LAST_CHECK_MS, now).apply()

                if (versionName.isNotBlank() && apkUrl.isNotBlank() && isRemoteNewer(versionName, BuildConfig.VERSION_NAME)) {
                    val info = AppUpdateInfo(
                        versionName = versionName,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize
                    )
                    saveCachedUpdate(appCtx, info)
                    _state.value = _state.value.copy(
                        availableUpdate = info,
                        isChecking = false,
                        error = null
                    )
                    if (notify) {
                        val lastNotified = sp.getString(KEY_LAST_NOTIFIED_VERSION, "").orEmpty()
                        if (lastNotified != versionName) {
                            VaultNotifications.postAppUpdateAvailable(appCtx, versionName)
                            sp.edit().putString(KEY_LAST_NOTIFIED_VERSION, versionName).apply()
                        }
                    }
                    Result.success(info)
                } else {
                    clearCachedUpdate(appCtx)
                    _state.value = _state.value.copy(
                        availableUpdate = null,
                        isChecking = false,
                        error = null
                    )
                    Result.success(null)
                }
            } finally {
                conn.disconnect()
            }
        } catch (t: Throwable) {
            _state.value = _state.value.copy(isChecking = false)
            Result.failure(t)
        }
    }

    suspend fun downloadAndLaunchInstaller(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        val update = _state.value.availableUpdate
            ?: return@withContext Result.failure(IllegalStateException("Brak dostępnej aktualizacji."))
        if (_state.value.isDownloading) {
            return@withContext Result.success(Unit)
        }
        val appCtx = context.applicationContext
        _state.value = _state.value.copy(
            isDownloading = true,
            downloadProgress = 0f,
            statusText = "Pobieranie v${update.versionName}…",
            error = null
        )
        try {
            val updatesDir = File(appCtx.cacheDir, "updates").apply { mkdirs() }
            cleanupDownloadedApks(appCtx)
            val safeName = update.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "PokeVault-update.apk" }
            val tempFile = File(updatesDir, "$safeName.tmp")
            val targetFile = File(updatesDir, safeName)

            val conn = (URL(update.apkDownloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PokeVault-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("HTTP $code podczas pobierania aktualizacji")
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: update.apkSizeBytes
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val progress = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                val pct = (progress * 100f).toInt()
                                _state.value = _state.value.copy(
                                    downloadProgress = progress,
                                    statusText = "Pobieranie v${update.versionName}… $pct%"
                                )
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val apkUri = FileProvider.getUriForFile(
                appCtx,
                "${appCtx.packageName}.fileprovider",
                targetFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appCtx.startActivity(installIntent)

            _state.value = _state.value.copy(
                isDownloading = false,
                downloadProgress = 1f,
                statusText = null,
                error = null
            )
            Result.success(Unit)
        } catch (t: Throwable) {
            val msg = t.localizedMessage ?: "Błąd pobierania aktualizacji"
            _state.value = _state.value.copy(
                isDownloading = false,
                downloadProgress = 0f,
                statusText = null,
                error = msg
            )
            VaultNotifications.postError(
                context = appCtx,
                title = "Błąd aktualizacji aplikacji",
                message = msg,
                notificationId = VaultNotifications.NOTIF_ID_APP_UPDATE
            )
            Result.failure(t)
        }
    }

    internal fun isRemoteNewer(remoteVersion: String, currentVersion: String): Boolean {
        val rBase = parseSemver(remoteVersion)
        val cBase = parseSemver(currentVersion)
        val maxLen = maxOf(rBase.size, cBase.size)
        for (i in 0 until maxLen) {
            val rv = rBase.getOrElse(i) { 0 }
            val cv = cBase.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        val rRank = parseSuffixRank(remoteVersion)
        val cRank = parseSuffixRank(currentVersion)
        if (rRank.first != cRank.first) return rRank.first > cRank.first
        if (rRank.second != cRank.second) return rRank.second > cRank.second
        return rRank.third > cRank.third
    }

    private fun parseSuffixRank(version: String): Triple<Int, Int, String> {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        val dashIdx = clean.indexOf('-')
        if (dashIdx < 0) return Triple(0, 0, "")
        val suffix = clean.substring(dashIdx + 1).trim().lowercase()
        if (suffix.isEmpty()) return Triple(0, 0, "")
        val num = Regex("""(\d+)$""").find(suffix)?.groupValues?.get(1)?.toIntOrNull() ?: 1
        return when {
            suffix.startsWith("hotfix") || suffix.startsWith("patch") || suffix.startsWith("fix") -> Triple(1, num, suffix)
            suffix.startsWith("rc") -> Triple(-1, num, suffix)
            suffix.startsWith("beta") -> Triple(-2, num, suffix)
            suffix.startsWith("alpha") -> Triple(-3, num, suffix)
            else -> Triple(1, num, suffix)
        }
    }

    private fun parseSemver(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .split('.')
            .map { it.trim().toIntOrNull() ?: 0 }

    private fun saveCachedUpdate(context: Context, info: AppUpdateInfo) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_AVAIL_VERSION, info.versionName)
            .putString(KEY_AVAIL_URL, info.apkDownloadUrl)
            .putString(KEY_AVAIL_NAME, info.apkFileName)
            .putLong(KEY_AVAIL_SIZE, info.apkSizeBytes)
            .apply()
    }

    private fun readCachedUpdate(context: Context): AppUpdateInfo? {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val v = sp.getString(KEY_AVAIL_VERSION, "").orEmpty()
        val url = sp.getString(KEY_AVAIL_URL, "").orEmpty()
        val name = sp.getString(KEY_AVAIL_NAME, "").orEmpty()
        val size = sp.getLong(KEY_AVAIL_SIZE, 0L)
        if (v.isBlank() || url.isBlank()) return null
        return AppUpdateInfo(v, url, name.ifBlank { "PokeVault-$v-release.apk" }, size)
    }

    private fun clearCachedUpdate(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_AVAIL_VERSION)
            .remove(KEY_AVAIL_URL)
            .remove(KEY_AVAIL_NAME)
            .remove(KEY_AVAIL_SIZE)
            .apply()
    }
}
