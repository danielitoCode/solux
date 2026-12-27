package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReservationCacheIsolationInstrumentedTest {

    @Test
    fun reservationMaterialsAreIsolatedByActor() = runBlocking {
        val database = inMemoryDatabase()
        try {
            val dao = database.materialsCacheDao()
            dao.upsertMaterials(
                listOf(
                    material("material-a", "actor-a"),
                    material("material-b", "actor-b")
                )
            )

            assertEquals(
                listOf("material-a"),
                dao.listMaterials("job-1", "actor-a").map { it.id }
            )
            assertEquals(
                listOf("material-b"),
                dao.listMaterials("job-1", "actor-b").map { it.id }
            )

            dao.clearMaterials("job-1", "actor-a")

            assertEquals(0, dao.listMaterials("job-1", "actor-a").size)
            assertEquals(
                listOf("material-b"),
                dao.listMaterials("job-1", "actor-b").map { it.id }
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun workAccessIsIsolatedAndClearedOnlyForItsActor() = runBlocking {
        val database = inMemoryDatabase()
        try {
            val dao = database.reservationCacheDao()
            dao.upsertWorkAccess(
                CachedReservationWorkAccessEntity(
                    reservationId = "job-1",
                    accessUserId = "actor-a",
                    engineerId = "engineer-a",
                    activeOperatorIds = "operator-a"
                )
            )
            dao.upsertWorkAccess(
                CachedReservationWorkAccessEntity(
                    reservationId = "job-1",
                    accessUserId = "actor-b",
                    engineerId = "engineer-b",
                    activeOperatorIds = "operator-b"
                )
            )

            assertEquals("engineer-a", dao.getWorkAccess("job-1", "actor-a")?.engineerId)
            assertEquals("engineer-b", dao.getWorkAccess("job-1", "actor-b")?.engineerId)

            dao.deleteWorkAccess("job-1", "actor-a")
            assertNull(dao.getWorkAccess("job-1", "actor-a"))
            assertEquals("engineer-b", dao.getWorkAccess("job-1", "actor-b")?.engineerId)

            dao.clearWorkAccessForUser("actor-b")
            assertNull(dao.getWorkAccess("job-1", "actor-b"))
        } finally {
            database.close()
        }
    }

    @Test
    fun sharedReservationCacheSurvivesAccountSwitchAndLogout() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = inMemoryDatabase()
        try {
            val dao = database.reservationCacheDao()
            dao.upsert(
                CachedReservationEntity(
                    id = "job-shared",
                    trackingCode = "SOLUX-001",
                    customerName = "Customer",
                    customerEmail = "customer@example.test",
                    customerPhone = "5550000",
                    serviceCategory = "installation",
                    preferredDate = "2026-12-18",
                    preferredTimeSlot = "morning",
                    address = "Test address",
                    notes = null,
                    status = "pending",
                    assignedTo = null,
                    accessUserId = "actor-a",
                    source = "direct",
                    intent = "install",
                    createdAt = "2026-12-18T00:00:00Z",
                    updatedAt = "2026-12-18T00:00:00Z"
                )
            )
            val cleaner = UserScopedCacheCleaner(context, database)

            cleaner.ensureOwner("actor-a")
            cleaner.ensureOwner("actor-b")
            cleaner.clear()

            assertNotNull(dao.getById("job-shared", "actor-b"))
        } finally {
            database.close()
            context.getSharedPreferences("user_scoped_cache_owner", 0)
                .edit()
                .clear()
                .commit()
        }
    }

    private fun inMemoryDatabase(): FacturadorDatabase {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return Room.inMemoryDatabaseBuilder(
            context,
            FacturadorDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    private fun material(id: String, actorId: String) =
        CachedReservationMaterialEntity(
            id = id,
            reservationId = "job-1",
            productId = "product-1",
            productName = "Material",
            unit = "unit",
            quantity = 1.0,
            unitCost = 10.0,
            adjustmentType = "NONE",
            adjustmentPercent = 0.0,
            notes = "",
            accessUserId = actorId
        )
}
