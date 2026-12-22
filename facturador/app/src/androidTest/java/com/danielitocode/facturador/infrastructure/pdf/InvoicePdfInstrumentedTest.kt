package com.danielitocode.facturador.infrastructure.pdf

import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.JobCloseout
import com.danielitocode.facturador.features.reservations.domain.entities.JobLaborLine
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.infrastructure.cache.InvoiceSnapshotEntity
import com.danielitocode.facturador.infrastructure.cache.toCloseoutPreview
import com.danielitocode.facturador.infrastructure.cache.toInvoiceSnapshotJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InvoicePdfInstrumentedTest {
    @Test
    fun generatesPdfAndExposesReadableShareUri() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val reservation = Reservation(
            id = "reservation-e2e-1",
            trackingCode = "SLX-E2E001",
            customerName = "Cliente de prueba",
            customerEmail = "cliente@example.test",
            customerPhone = "+1 555 0100",
            serviceCategory = "Instalación solar",
            preferredDate = "2026-12-13",
            preferredTimeSlot = "09:00-12:00",
            address = "Miami, FL",
            status = ReservationStatus.COMPLETED,
            createdAt = "2026-12-13T09:00:00Z",
            updatedAt = "2026-12-13T12:00:00Z"
        )
        val preview = CloseoutPreview(
            materials = listOf(
                ReservationMaterialLine(
                    id = "material-e2e-1",
                    productName = "Cable solar",
                    unit = "m",
                    quantity = 2.0,
                    unitCost = 3.0
                )
            ),
            labor = listOf(JobLaborLine("Instalación", 2.0, 50.0, "pending")),
            closeout = JobCloseout(
                id = "closeout-e2e-1",
                materialCost = 6.0,
                materialsCharge = 6.0,
                laborCost = 50.0,
                laborCharge = 60.0,
                otherCharge = 4.0,
                totalCharge = 64.02,
                estimatedMargin = 14.0,
                notes = "Prueba instrumentada",
                closedAt = "2026-12-13T12:00:00Z",
                materialsConfirmedBy = "engineer-e2e",
                materialsConfirmedAt = "2026-12-13T11:59:00Z",
                materialCostUsd = 0.02,
                materialsChargeUsd = 0.02,
                exchangeRate = 300.0,
                exchangeRateAt = "2026-12-13T11:58:00Z",
                exchangeRateSource = "DIRECTORIO_CUBANO"
            )
        )

        // Simula restauración del snapshot persistido antes de generar PDF sin red.
        val offlinePreview = InvoiceSnapshotEntity(
            reservationId = reservation.id,
            accessUserId = "user-e2e",
            snapshotJson = preview.toInvoiceSnapshotJson()
        ).toCloseoutPreview()
        val file = InvoicePdfGenerator().generate(
            context.filesDir,
            reservation,
            offlinePreview,
            "user-e2e",
            InvoiceBranding(companyName = "SOLUX E2E", tagline = "SERVICIOS TÉCNICOS")
        )
        assertTrue(file.isFile)
        assertTrue(file.length() > 100L)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        assertEquals("application/pdf", context.contentResolver.getType(uri))
        val header = context.contentResolver.openInputStream(uri)!!.use {
            ByteArray(5).also { bytes -> assertEquals(5, it.read(bytes)) }.decodeToString()
        }
        assertTrue(header.startsWith("%PDF-"))
        file.delete()
    }
}
