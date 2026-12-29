package com.example.data.remote

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Foreground service keeping module downloads & Room imports alive in the background
 * after the user leaves the app or locks the screen, while showing live % progress.
 */
class ModuleInstallForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val eraName = intent?.getStringExtra(EXTRA_ERA_NAME).orEmpty().ifBlank { "Moduł kart" }
        val queuedRemaining = intent?.getIntExtra(EXTRA_QUEUED, 0) ?: 0
        val progress = intent?.getFloatExtra(EXTRA_PROGRESS, 0f) ?: 0f
        val statusText = intent?.getStringExtra(EXTRA_STATUS).orEmpty().ifBlank { "Przygotowanie…" }

        val notification = VaultNotifications.buildModuleProgressNotification(
            context = this,
            eraName = eraName,
            queuedRemaining = queuedRemaining,
            progress = progress,
            statusText = statusText,
            ongoing = true
        )

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    VaultNotifications.NOTIF_ID_MODULE_PROGRESS,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(VaultNotifications.NOTIF_ID_MODULE_PROGRESS, notification)
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "com.example.action.MODULE_INSTALL_START"
        private const val ACTION_STOP = "com.example.action.MODULE_INSTALL_STOP"
        private const val EXTRA_ERA_NAME = "era_name"
        private const val EXTRA_QUEUED = "queued"
        private const val EXTRA_PROGRESS = "progress"
        private const val EXTRA_STATUS = "status"

        fun start(
            context: Context,
            eraName: String,
            queuedRemaining: Int,
            progress: Float,
            statusText: String
        ) {
            val intent = Intent(context, ModuleInstallForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ERA_NAME, eraName)
                putExtra(EXTRA_QUEUED, queuedRemaining)
                putExtra(EXTRA_PROGRESS, progress)
                putExtra(EXTRA_STATUS, statusText)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, ModuleInstallForegroundService::class.java))
            }
            VaultNotifications.cancelModuleProgress(context)
        }
    }
}
