package com.example.data.remote

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.ui.util.Formatters

object VaultNotifications {
    const val CHANNEL_ERRORS = "vault_errors"
    const val CHANNEL_PRICE_SILENT = "vault_price_updates_silent"
    const val CHANNEL_MODULES_SILENT = "vault_module_install_silent"
    const val CHANNEL_UPDATES = "vault_app_updates"

    private const val OBSOLETE_CHANNEL_HIRES_ERRORS = "hires_download_errors"

    const val NOTIF_ID_PRICE_UPDATE = 5101
    const val NOTIF_ID_MODULE_PROGRESS = 5102
    const val NOTIF_ID_MODULE_ERROR = 5103
    const val NOTIF_ID_SYNC_ERROR = 5104
    const val NOTIF_ID_APP_UPDATE = 5105
    const val NOTIF_ID_TEST_ERROR = 5107
    const val NOTIF_ID_COLLECTR_PROGRESS = 5108
    const val NOTIF_ID_COLLECTR_REPORT = 5109

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Registers all notification channels upfront so they immediately appear in Android's
     * App Notification Settings screen, and removes obsolete legacy channels.
     */
    fun registerAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.deleteNotificationChannel(OBSOLETE_CHANNEL_HIRES_ERRORS) }

        ensureChannel(
            context = context,
            id = CHANNEL_PRICE_SILENT,
            name = "Aktualizowanie kolekcji",
            description = "Ciche powiadomienia o nowych cenach kolekcji pobranych z Cardmarket S3.",
            importance = NotificationManager.IMPORTANCE_LOW
        )
        ensureChannel(
            context = context,
            id = CHANNEL_MODULES_SILENT,
            name = "Instalacja modułów",
            description = "Pokazuje postęp pobierania i instalacji modułów kart w tle.",
            importance = NotificationManager.IMPORTANCE_LOW
        )
        ensureChannel(
            context = context,
            id = CHANNEL_UPDATES,
            name = "Aktualizacje aplikacji",
            description = "Informuje o dostępności nowej wersji PokéVault na GitHub Releases.",
            importance = NotificationManager.IMPORTANCE_DEFAULT
        )
        ensureChannel(
            context = context,
            id = CHANNEL_ERRORS,
            name = "Błędy",
            description = "Wszystkie błędy aplikacji: moduły, grafiki hi-res, synchronizacja cen i aktualizacje.",
            importance = NotificationManager.IMPORTANCE_DEFAULT
        )
    }

    private fun ensureChannel(
        context: Context,
        id: String,
        name: String,
        description: String,
        importance: Int
    ): NotificationManager? {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(id, name, importance).apply {
                this.description = description
                if (importance <= NotificationManager.IMPORTANCE_LOW) {
                    setSound(null, null)
                    enableVibration(false)
                }
            }
            nm.createNotificationChannel(channel)
        }
        return nm
    }

    fun postError(context: Context, title: String, message: String, notificationId: Int) {
        if (!hasPermission(context)) return
        ensureChannel(
            context = context,
            id = CHANNEL_ERRORS,
            name = "Błędy",
            description = "Wszystkie błędy aplikacji: moduły, grafiki hi-res, synchronizacja cen i aktualizacje.",
            importance = NotificationManager.IMPORTANCE_DEFAULT
        ) ?: return
        val notification = NotificationCompat.Builder(context, CHANNEL_ERRORS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    fun postPriceUpdateSilent(
        context: Context,
        totalValuePln: Double,
        deltaPln: Double?,
        deltaPct: Double?,
        allowInForeground: Boolean = false
    ) {
        if (!hasPermission(context)) return
        if (!allowInForeground && com.example.PokeVaultApp.isInForeground) return
        ensureChannel(
            context = context,
            id = CHANNEL_PRICE_SILENT,
            name = "Aktualizowanie kolekcji",
            description = "Ciche powiadomienia o nowych cenach kolekcji pobranych z Cardmarket S3.",
            importance = NotificationManager.IMPORTANCE_LOW
        ) ?: return

        val valueText = Formatters.formatPln(totalValuePln)
        val body = if (deltaPln != null && deltaPct != null) {
            val sign = if (deltaPln >= 0.0) "+" else "-"
            val absPln = kotlin.math.abs(deltaPln)
            val absPct = kotlin.math.abs(deltaPct)
            val pctStr = String.format(java.util.Locale("pl", "PL"), "%.2f%%", absPct)
            "Wycena: $valueText ($sign${Formatters.formatPln(absPln)} • $sign$pctStr)"
        } else {
            "Aktualna wycena kolekcji: $valueText"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_PRICE_SILENT)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Zaktualizowano ceny kolekcji")
            .setContentText(body)
            .setSilent(true)
            .setSound(null)
            .setVibrate(null)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_PRICE_UPDATE, notification)
        }
    }

    fun buildModuleProgressNotification(
        context: Context,
        eraName: String,
        queuedRemaining: Int,
        progress: Float,
        statusText: String,
        ongoing: Boolean = true
    ): Notification {
        ensureChannel(
            context = context,
            id = CHANNEL_MODULES_SILENT,
            name = "Instalacja modułów",
            description = "Pokazuje postęp pobierania i instalacji modułów kart w tle.",
            importance = NotificationManager.IMPORTANCE_LOW
        )
        val suffix = if (queuedRemaining > 0) " (+$queuedRemaining w kolejce)" else ""
        val pct = (progress.coerceIn(0f, 1f) * 100f).toInt()
        return NotificationCompat.Builder(context, CHANNEL_MODULES_SILENT)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Instalowanie: $eraName$suffix")
            .setContentText(statusText)
            .setSubText("$pct%")
            .setProgress(100, pct, false)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun postModuleProgressSilent(
        context: Context,
        eraName: String,
        queuedRemaining: Int,
        progress: Float,
        statusText: String,
        ongoing: Boolean = true
    ) {
        if (!hasPermission(context)) return
        val notification = buildModuleProgressNotification(
            context = context,
            eraName = eraName,
            queuedRemaining = queuedRemaining,
            progress = progress,
            statusText = statusText,
            ongoing = ongoing
        )
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_MODULE_PROGRESS, notification)
        }
    }

    fun postAppUpdateAvailable(
        context: Context,
        versionName: String
    ) {
        if (!hasPermission(context)) return
        ensureChannel(
            context = context,
            id = CHANNEL_UPDATES,
            name = "Aktualizacje aplikacji",
            description = "Informuje o dostępności nowej wersji PokéVault na GitHub Releases.",
            importance = NotificationManager.IMPORTANCE_DEFAULT
        ) ?: return
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIF_ID_APP_UPDATE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Dostępna aktualizacja PokéVault v$versionName")
            .setContentText("Otwórz Ustawienia, aby pobrać i zainstalować nową wersję.")
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_APP_UPDATE, notification)
        }
    }

    fun cancelModuleProgress(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID_MODULE_PROGRESS)
        }
    }

    fun postCollectrProgressSilent(
        context: Context,
        statusText: String
    ) {
        if (!hasPermission(context)) return
        ensureChannel(
            context = context,
            id = CHANNEL_PRICE_SILENT,
            name = "Aktualizowanie kolekcji",
            description = "Ciche powiadomienia o nowych cenach kolekcji pobranych z Cardmarket S3.",
            importance = NotificationManager.IMPORTANCE_LOW
        ) ?: return
        val notification = NotificationCompat.Builder(context, CHANNEL_PRICE_SILENT)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Import kolekcji z Collectr")
            .setContentText(statusText)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_COLLECTR_PROGRESS, notification)
        }
    }

    fun cancelCollectrProgress(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID_COLLECTR_PROGRESS)
        }
    }

    fun postCollectrUnimportedReport(
        context: Context,
        importedCount: Int,
        alreadyPresentCount: Int,
        skippedLines: List<String>
    ) {
        if (!hasPermission(context)) return
        if (skippedLines.isEmpty()) {
            ensureChannel(
                context = context,
                id = CHANNEL_PRICE_SILENT,
                name = "Aktualizowanie kolekcji",
                description = "Ciche powiadomienia o nowych cenach kolekcji pobranych z Cardmarket S3.",
                importance = NotificationManager.IMPORTANCE_LOW
            ) ?: return
            val summary = buildString {
                append("Zaimportowano 100% pozycji ($importedCount)")
                if (alreadyPresentCount > 0) append(" • już w kolekcji: $alreadyPresentCount")
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_PRICE_SILENT)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Zakończono import z Collectr")
                .setContentText(summary)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .build()
            runCatching {
                NotificationManagerCompat.from(context).notify(NOTIF_ID_COLLECTR_REPORT, notification)
            }
            return
        }

        val maxShown = 14
        val preview = skippedLines.take(maxShown).joinToString("\n") { "• $it" }
        val overflow = skippedLines.size - maxShown
        val fullBody = buildString {
            append("Zaimportowano: $importedCount")
            if (alreadyPresentCount > 0) append(" (już było: $alreadyPresentCount)")
            append(" • Pominięto: ${skippedLines.size}\n")
            append(preview)
            if (overflow > 0) {
                append("\n…oraz $overflow kolejnych pozycji.")
            }
        }
        postError(
            context = context,
            title = "Collectr: nie zaimportowano ${skippedLines.size} pozycji",
            message = fullBody,
            notificationId = NOTIF_ID_COLLECTR_REPORT
        )
    }
}
