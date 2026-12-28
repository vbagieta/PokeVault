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
import com.example.ui.util.Formatters

object VaultNotifications {
    private const val CHANNEL_ERRORS = "vault_errors"
    private const val CHANNEL_PRICE_SILENT = "vault_price_updates_silent"
    private const val CHANNEL_MODULES_SILENT = "vault_module_install_silent"

    const val NOTIF_ID_PRICE_UPDATE = 5101
    const val NOTIF_ID_MODULE_PROGRESS = 5102
    const val NOTIF_ID_MODULE_ERROR = 5103
    const val NOTIF_ID_SYNC_ERROR = 5104

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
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
            val existing = nm.getNotificationChannel(id)
            if (existing == null) {
                val channel = NotificationChannel(id, name, importance).apply {
                    this.description = description
                    if (importance <= NotificationManager.IMPORTANCE_LOW) {
                        setSound(null, null)
                        enableVibration(false)
                    }
                }
                nm.createNotificationChannel(channel)
            }
        }
        return nm
    }

    fun postError(context: Context, title: String, message: String, notificationId: Int) {
        if (!hasPermission(context)) return
        ensureChannel(
            context = context,
            id = CHANNEL_ERRORS,
            name = "Błędy i problemy",
            description = "Powiadamia o błędach pobierania modułów, grafik oraz synchronizacji cen.",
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
        deltaPct: Double?
    ) {
        if (!hasPermission(context)) return
        ensureChannel(
            context = context,
            id = CHANNEL_PRICE_SILENT,
            name = "Aktualizacje cen (ciche)",
            description = "Ciche powiadomienia o nowych cenach kolekcji z Cardmarket S3.",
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

    fun postModuleProgressSilent(
        context: Context,
        eraName: String,
        queuedRemaining: Int,
        progress: Float,
        statusText: String
    ) {
        if (!hasPermission(context)) return
        ensureChannel(
            context = context,
            id = CHANNEL_MODULES_SILENT,
            name = "Instalacja modułów (ciche)",
            description = "Pokazuje postęp instalacji modułów kart w tle.",
            importance = NotificationManager.IMPORTANCE_LOW
        ) ?: return

        val suffix = if (queuedRemaining > 0) " (+$queuedRemaining w kolejce)" else ""
        val pct = (progress.coerceIn(0f, 1f) * 100).toInt()
        val notification = NotificationCompat.Builder(context, CHANNEL_MODULES_SILENT)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Instalowanie: $eraName$suffix")
            .setContentText(statusText)
            .setProgress(100, pct, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_MODULE_PROGRESS, notification)
        }
    }

    fun cancelModuleProgress(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID_MODULE_PROGRESS)
        }
    }
}
