package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PendingMutationDaoInstrumentedTest {

    @Test
    fun failedMutationCanBeReactivatedWithoutChangingActorOrIdempotencyKey() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(
            context,
            FacturadorDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val dao = database.pendingMutationDao()
            val id = dao.insert(
                PendingMutationEntity(
                    type = MutationTypes.ADD_RESERVATION_MATERIAL,
                    payloadJson = """{"reservationId":"job-1"}""",
                    idempotencyKey = "operation-1",
                    status = MutationStatus.FAILED.name,
                    attempts = 2,
                    lastError = "network_unavailable",
                    actorUserId = "actor-a"
                )
            )
            assertTrue(id > 0)

            val failed = dao.findByKey("operation-1", "actor-a")!!
            dao.updateProgress(
                id = failed.id,
                actorUserId = failed.actorUserId,
                status = MutationStatus.PENDING.name,
                attempts = failed.attempts,
                lastError = null
            )

            val reactivated = dao.findByKey("operation-1", "actor-a")!!
            assertEquals(id, reactivated.id)
            assertEquals("actor-a", reactivated.actorUserId)
            assertEquals("operation-1", reactivated.idempotencyKey)
            assertEquals(MutationStatus.PENDING.name, reactivated.status)
            assertEquals(2, reactivated.attempts)
            assertEquals(1, dao.pendingCount("actor-a"))
            assertTrue(dao.listReady("actor-b").isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun orderedOfflineBatchSurvivesProcessRestartAndConflictRequiresExplicitResolution() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "p0-offline-replay-instrumented.db"
        val actorId = "11111111-1111-4111-8111-111111111111"
        val reservationId = "33333333-3333-4333-8333-333333333333"
        context.deleteDatabase(databaseName)
        val operations = listOf(
            Triple(MutationTypes.SAVE_TECHNICAL_SURVEY, "p0-offline-survey-v1",
                """{"reservationId":"33333333-3333-4333-8333-333333333333","surveyData":{"panel_count":4}}"""),
            Triple(MutationTypes.SAVE_BUSINESS_ESTIMATE, "p0-offline-estimate-v1",
                """{"reservationId":"33333333-3333-4333-8333-333333333333","localRevision":1,"expectedVersion":0,"operationKey":"p0-offline-estimate-v1"}"""),
            Triple(MutationTypes.ADD_RESERVATION_MATERIAL, "p0-offline-material-v1",
                """{"reservationId":"33333333-3333-4333-8333-333333333333","quantity":2,"unitCost":1250.0}"""),
            Triple(MutationTypes.CLOSE_RESERVATION_JOB, "p0-offline-close-v1",
                """{"reservationId":"33333333-3333-4333-8333-333333333333","operationKey":"p0-offline-close-v1","laborCharge":80.0}""")
        )
        try {
            var database = Room.databaseBuilder(context, FacturadorDatabase::class.java, databaseName)
                .allowMainThreadQueries().build()
            var dao = database.pendingMutationDao()
            operations.forEachIndexed { index, operation ->
                val inserted = dao.insert(PendingMutationEntity(
                    type = operation.first, payloadJson = operation.third, idempotencyKey = operation.second,
                    actorUserId = actorId, createdAtMs = 1000L + index, updatedAtMs = 1000L + index
                ))
                assertTrue("operation insert failed at index " + index, inserted > 0)
            }
            database.close()

            // Reabrir DB persistente simula recreación del proceso.
            database = Room.databaseBuilder(context, FacturadorDatabase::class.java, databaseName)
                .allowMainThreadQueries().build()
            dao = database.pendingMutationDao()
            val restored = dao.listReady(actorId, 10)
            assertEquals(4, restored.size)
            assertEquals(operations.map { it.second }, restored.map { it.idempotencyKey })
            assertEquals(listOf(1000L, 1001L, 1002L, 1003L), restored.map { it.createdAtMs })
            assertTrue(restored.all { it.actorUserId == actorId })

            val estimate = restored[1]
            val originalPayload = estimate.payloadJson
            dao.updateProgress(estimate.id, actorId, MutationStatus.CONFLICT.name, 1,
                "business_estimate_conflict: expected version 0, remote version 1")
            val automaticallyReady = dao.listReady(actorId, 10)
            assertEquals(
                "Conflict must block following operations until explicit resolution",
                listOf("p0-offline-survey-v1"),
                automaticallyReady.map { it.idempotencyKey }
            )
            val conflicted = dao.findByKey("p0-offline-estimate-v1", actorId)!!
            assertEquals(MutationStatus.CONFLICT.name, conflicted.status)
            assertEquals(originalPayload, conflicted.payloadJson)
            assertEquals("business_estimate_conflict: expected version 0, remote version 1", conflicted.lastError)
            assertTrue(dao.listReady("22222222-2222-4222-8222-222222222222", 10).isEmpty())

            val resolved = dao.resolveConflict(
                conflicted.id, actorId, "explicit_resolution"
            )
            assertEquals(1, resolved)
            assertEquals(
                listOf("p0-offline-survey-v1", "p0-offline-material-v1", "p0-offline-close-v1"),
                dao.listReady(actorId, 10).map { it.idempotencyKey }
            )
            database.close()
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

}
