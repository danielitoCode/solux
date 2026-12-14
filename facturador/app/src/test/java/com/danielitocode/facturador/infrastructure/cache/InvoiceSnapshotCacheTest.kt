package com.danielitocode.facturador.infrastructure.cache

import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.JobCloseout
import com.danielitocode.facturador.features.reservations.domain.entities.JobLaborLine
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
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
                materialsConfirmedAt = "2026-12-13T11:59:00Z"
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
            snapshotJson = preview.toInvoiceSnapshotJson()
        ).toCloseoutPreview()

        assertEquals(111.0, restored.closeout?.totalCharge ?: 0.0, 0.0)
        assertEquals(95.0, restored.closeout?.laborCharge ?: 0.0, 0.0)
        assertEquals(1, restored.materials.size)
        assertEquals(11.0, restored.materials.single().lineTotal, 0.0)
        assertEquals("Instalación", restored.labor.single().roleDescription)
        assertEquals(BigDecimal("2.50"), restored.customerMaterials.single().quantity)
        assertNotNull(restored.closeout?.materialsConfirmedAt)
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
