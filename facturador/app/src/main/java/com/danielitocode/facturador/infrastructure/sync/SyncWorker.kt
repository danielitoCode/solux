package com.danielitocode.facturador.infrastructure.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {

    private val mutationQueue: MutationQueue by inject()
    private val dao: PendingMutationDao by inject()
    private val businessEstimateRepository: BusinessEstimateRepository by inject()

    override suspend fun doWork(): Result {
        return try {
            dao.recoverInterruptedMutations()
            businessEstimateRepository.enqueuePendingLocalChanges()
            mutationQueue.processPending()
            val remaining = dao.pendingCount()
            if (remaining > 0 && runAttemptCount < 5) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (_: Throwable) {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val TAG = "facturador_sync"
        const val UNIQUE_NAME = "facturador_pending_mutations_sync"
    }
}
