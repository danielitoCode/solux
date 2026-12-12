package com.danielitocode.facturador.infrastructure.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {

    private val mutationQueue: MutationQueue by inject()

    override suspend fun doWork(): Result {
        return try {
            mutationQueue.processPending()
            val remaining = mutationQueue.observePendingCount() // just trigger; count via dao
            // Re-check: if still pending and network flaky, retry later
            Result.success()
        } catch (t: Throwable) {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val TAG = "facturador_sync"
        const val UNIQUE_NAME = "facturador_pending_mutations_sync"
    }
}
