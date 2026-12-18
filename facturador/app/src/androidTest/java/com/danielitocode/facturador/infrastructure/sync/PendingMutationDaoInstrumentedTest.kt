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
}
