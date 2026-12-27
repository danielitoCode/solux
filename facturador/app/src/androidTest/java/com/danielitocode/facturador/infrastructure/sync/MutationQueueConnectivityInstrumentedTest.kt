package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.danielitocode.facturador.infrastructure.network.NetworkStatus
import com.danielitocode.facturador.infrastructure.security.OfflineLeaseStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MutationQueueConnectivityInstrumentedTest {

    @Test
    fun realQueuePausesOnDisconnectStopsAtBackendConflictAndResumesAfterExplicitResolution() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(
            context,
            FacturadorDatabase::class.java
        ).allowMainThreadQueries().build()
        val actor = "11111111-1111-4111-8111-111111111111"
        val reservation = "33333333-3333-4333-8333-333333333333"
        val network = ControlledNetworkStatus()
        val executor = DeterministicBackendExecutor(actor)
        val scheduler = RecordingSyncScheduler()
        val queue = MutationQueue(
            dao = database.pendingMutationDao(),
            executor = executor,
            networkMonitor = network,
            syncScheduler = scheduler,
            offlineLeaseStore = OfflineLeaseStore(context)
        )

        try {
            val estimatePayload = buildJsonObject { put("reservationId", reservation) }
            val surveyPayload = buildJsonObject { put("reservationId", reservation) }
            val estimateKey = "p0-conflict-estimate-v1"
            val surveyKey = "p0-after-conflict-survey-v1"

            queue.enqueuePending(
                MutationTypes.SAVE_BUSINESS_ESTIMATE, estimatePayload, estimateKey
            ).getOrThrow()
            queue.enqueuePending(
                MutationTypes.SAVE_TECHNICAL_SURVEY, surveyPayload, surveyKey
            ).getOrThrow()

            network.online = false
            assertEquals(0, queue.processPending())
            assertTrue(executor.executedTypes.isEmpty())

            network.online = true
            assertEquals(0, queue.processPending())
            assertEquals(listOf(MutationTypes.SAVE_BUSINESS_ESTIMATE), executor.executedTypes)

            val dao = database.pendingMutationDao()
            val conflicted = dao.findByKey(estimateKey, actor)!!
            val originalPayload = conflicted.payloadJson
            assertEquals(MutationStatus.CONFLICT.name, conflicted.status)
            assertTrue(dao.listReady(actor, 10).isEmpty())
            assertEquals(0, queue.processPending())
            assertEquals(
                listOf(MutationTypes.SAVE_BUSINESS_ESTIMATE),
                executor.executedTypes
            )

            assertTrue(queue.resolveConflictForReservation(
                reservation,
                ConflictResolution.USE_REMOTE
            ))
            val resolved = dao.findByKey(estimateKey, actor)!!
            assertEquals(MutationStatus.RESOLVED.name, resolved.status)
            assertEquals(originalPayload, resolved.payloadJson)
            assertEquals(listOf(surveyKey), dao.listReady(actor, 10).map { it.idempotencyKey })

            assertEquals(1, queue.processPending())
            assertEquals(
                listOf(MutationTypes.SAVE_BUSINESS_ESTIMATE, MutationTypes.SAVE_TECHNICAL_SURVEY),
                executor.executedTypes
            )
            assertTrue(dao.listReady(actor, 10).isEmpty())
            assertFalse(dao.findByKey(estimateKey, actor)!!.status == MutationStatus.PENDING.name)
            assertTrue(scheduler.calls >= 2)
        } finally {
            database.close()
        }
    }

    private class ControlledNetworkStatus : NetworkStatus {
        var online: Boolean = true
        override fun isOnline(): Boolean = online
    }

    private class RecordingSyncScheduler : SyncScheduling {
        var calls: Int = 0
        override fun enqueueNow() { calls++ }
    }

    private class DeterministicBackendExecutor(
        private val actor: String
    ) : MutationExecution {
        val executedTypes = mutableListOf<String>()

        override suspend fun currentUserId(): String = actor

        override suspend fun execute(
            type: String,
            payloadJson: String,
            expectedActorUserId: String
        ): Result<Unit> {
            check(expectedActorUserId == actor)
            executedTypes += type
            return if (type == MutationTypes.SAVE_BUSINESS_ESTIMATE) {
                Result.failure(IllegalStateException(
                    "business_estimate_conflict: expected version 0, remote version 1"
                ))
            } else {
                Result.success(Unit)
            }
        }
    }
}
