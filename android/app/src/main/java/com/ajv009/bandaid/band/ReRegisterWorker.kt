package com.ajv009.bandaid.band

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ajv009.bandaid.App
import java.util.concurrent.TimeUnit

/**
 * Re-registers with Gadgetbridge every 15 minutes (the shortest WorkManager period), so the link recovers
 * after Gadgetbridge is updated, restarted or its settings are cleared.
 */
class ReRegisterWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        App.get(applicationContext).gb.register()
        return Result.success()
    }

    companion object {
        const val INTERVAL_MINUTES = 15L
        /** Keep the existing schedule when one is already queued. */
        const val POLICY = "keep"
        private const val NAME = "gb-reregister"

        /** Queues the periodic job once; later calls keep the existing one. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ReRegisterWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES).build(),
            )
        }
    }
}
