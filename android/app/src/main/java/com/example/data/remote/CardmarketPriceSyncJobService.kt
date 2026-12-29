package com.example.data.remote

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.PokeVaultApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Periodic background JobService that checks Cardmarket's daily price guide twice a day
 * (morning & evening, every ~12 hours) when network is available, and updates local prices
 * whenever a newer price guide file is published.
 */
class CardmarketPriceSyncJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = application as? PokeVaultApp ?: return false
        runningJob = serviceScope.launch {
            try {
                app.container.repository.checkAndSyncCardmarketPricesIfDue(applicationContext)
                AppUpdateManager.checkForUpdateIfDue(applicationContext, force = true, notify = true)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        runningJob?.cancel()
        return true
    }

    companion object {
        private const val JOB_ID = 6401
        private const val TWICE_DAILY_INTERVAL_MS = 12L * 60L * 60L * 1000L
        private const val FLEX_INTERVAL_MS = 3L * 60L * 60L * 1000L

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val existing = scheduler.getPendingJob(JOB_ID)
            if (existing != null && existing.isPersisted) return

            val component = ComponentName(context, CardmarketPriceSyncJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(TWICE_DAILY_INTERVAL_MS, FLEX_INTERVAL_MS)
                .setPersisted(true)
                .build()
            scheduler.schedule(jobInfo)
        }
    }
}
