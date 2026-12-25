package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TechnicalSurveyCacheInstrumentedTest {
    @Test
    fun surveySnapshotsArePersistedAndIsolatedByActor() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(
            context,
            FacturadorDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val dao = database.technicalSurveyCacheDao()
            dao.upsert(
                TechnicalSurveyCacheEntity(
                    reservationId = "reservation-1",
                    accessUserId = "engineer-a",
                    surveyJson = """{"panel_count":4,"base_count":4}"""
                )
            )

            assertEquals(
                """{"panel_count":4,"base_count":4}""",
                dao.get("reservation-1", "engineer-a")?.surveyJson
            )
            assertNull(dao.get("reservation-1", "engineer-b"))
        } finally {
            database.close()
        }
    }
}
