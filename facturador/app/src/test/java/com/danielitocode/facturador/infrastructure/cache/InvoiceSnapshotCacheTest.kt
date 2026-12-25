package com.danielitocode.facturador.infrastructure.cache

import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.JobCloseout
import com.danielitocode.facturador.features.reservations.domain.entities.JobLaborLine
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class InvoiceSnapshotCacheTest {
    @Test
    fun confirmedInvoiceSnapshotRoundTripsWithoutRecalculatingTotals() {
        val preview = CloseoutPreview(
            materials = listOf(
                ReservationMaterialLine(
                    id = "material-1",
                    productId = "product-1",
                    productName = "Cable solar",
                    unit = "m",
                    quantity = 4.0,
                    unitCost = 2.5,
                    adjustmentType = AdjustmentType.MARKUP,
                    adjustmentPercent = 10.0,
                    notes = "Tramo principal"
                )
            ),
            labor = listOf(JobLaborLine("Instalación", 3.5, 80.0, "pending")),
            closeout = JobCloseout(
                id = "closeout-1",
                materialCost = 10.0,
                materialsCharge = 11.0,
                laborCost = 80.0,
                laborCharge = 95.0,
                otherCharge = 5.0,
                totalCharge = 111.0,
                estimatedMargin = 21.0,
                notes = "Cargo adicional",
                closedAt = "2026-12-13T12:00:00Z",
                materialsConfirmedBy = "engineer-1",
                materialsConfirmedAt = "2026-12-13T11:59:00Z",
                materialCostUsd = 0.03,
                materialsChargeUsd = 0.04,
                exchangeRate = 300.0,
                exchangeRateAt = "2026-12-13T11:58:00Z",
                exchangeRateSource = "DIRECTORIO_CUBANO"
            ),
            customerMaterials = listOf(
                CustomerProvidedMaterial(
                    id = "customer-material-1",
                    reservationId = "reservation-1",
                    consumableEstimateId = null,
                    productId = null,
                    description = "Tubería aportada por cliente",
                    quantity = BigDecimal("2.50"),
                    unit = "m",
                    recordedBy = "engineer-1"
                )
            )
        )

        val restored = InvoiceSnapshotEntity(
            reservationId = "reservation-1",
            accessUserId = "user-1",
            snapshotJson = preview.toInvoiceSnapshotJson()
        ).toCloseoutPreview()

        assertEquals(111.0, restored.closeout?.totalCharge ?: 0.0, 0.0)
        assertEquals(95.0, restored.closeout?.laborCharge ?: 0.0, 0.0)
        assertEquals(1, restored.materials.size)
        assertEquals(11.0, restored.materials.single().lineTotal, 0.0)
        assertEquals("Instalación", restored.labor.single().roleDescription)
        assertEquals(BigDecimal("2.50"), restored.customerMaterials.single().quantity)
        assertNotNull(restored.closeout?.materialsConfirmedAt)
        assertEquals(300.0, restored.closeout?.exchangeRate ?: 0.0, 0.0)
        assertEquals("DIRECTORIO_CUBANO", restored.closeout?.exchangeRateSource)
    }

    @Test
    fun reservationHeaderIsCachedWithInvoiceSnapshot() {
        val reservation = Reservation(
            id = "reservation-1",
            trackingCode = "SLX-12345678",
            customerName = "Cliente",
            customerEmail = "cliente@example.com",
            customerPhone = "+1 555 0100",
            serviceCategory = "Instalación",
            preferredDate = "2026-12-13",
            preferredTimeSlot = "AM",
            address = "Calle 1",
            status = ReservationStatus.COMPLETED,
            createdAt = "2026-12-01T10:00:00Z",
            updatedAt = "2026-12-13T12:00:00Z"
        )
        val preview = CloseoutPreview(
            materials = emptyList(),
            labor = listOf(JobLaborLine("Instalación", 2.0, 50.0, "accrued")),
            closeout = JobCloseout(
                id = "closeout-1",
                materialCost = 0.0,
                materialsCharge = 0.0,
                laborCost = 50.0,
                laborCharge = 60.0,
                otherCharge = 0.0,
                totalCharge = 60.0,
                estimatedMargin = 10.0,
                notes = "",
                closedAt = "2026-12-13T12:00:00Z",
                materialsConfirmedAt = "2026-12-13T11:59:00Z",
                materialCostUsd = 0.0,
                materialsChargeUsd = 0.0,
                exchangeRate = 300.0,
                exchangeRateAt = "2026-12-13T11:58:00Z",
                exchangeRateSource = "DIRECTORIO_CUBANO"
            )
        )
        val entity = InvoiceSnapshotEntity(
            reservationId = reservation.id,
            accessUserId = "user-1",
            snapshotJson = preview.toInvoiceSnapshotJson(reservation)
        )

        assertEquals("SLX-12345678", entity.toReservation()?.trackingCode)
        assertEquals("Cliente", entity.toReservation()?.customerName)
        assertEquals(ReservationStatus.COMPLETED, entity.toReservation()?.status)
        assertEquals("Instalación", entity.toCloseoutPreview().labor.single().roleDescription)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unconfirmedCloseoutCannotBeCachedAsInvoice() {
        CloseoutPreview(
            materials = emptyList(),
            labor = emptyList(),
            closeout = JobCloseout(
                id = "closeout-unconfirmed",
                materialCost = 0.0,
                materialsCharge = 0.0,
                laborCost = 0.0,
                laborCharge = 0.0,
                otherCharge = 0.0,
                totalCharge = 0.0,
                estimatedMargin = 0.0,
                notes = "",
                closedAt = "2026-12-13T12:00:00Z"
            )
        ).toInvoiceSnapshotJson()
    }
}
