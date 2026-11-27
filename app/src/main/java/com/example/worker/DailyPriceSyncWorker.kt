package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.PokeVaultApp

class DailyPriceSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PokeVaultApp ?: return Result.failure()
        val repository = app.container.repository
        val outcome = repository.syncPricesAndRates(force = false)
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "pokevault_daily_price_sync"
    }
}
