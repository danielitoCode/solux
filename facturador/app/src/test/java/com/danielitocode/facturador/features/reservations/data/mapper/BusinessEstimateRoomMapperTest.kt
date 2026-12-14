package com.danielitocode.facturador.features.reservations.data.mapper

import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class BusinessEstimateRoomMapperTest {

    @Test
    fun laborEstimate_roundTripsBigDecimalWithoutPrecisionLoss() {
        val original = LaborEstimate(
            id = "labor-1",
            reservationId = "job-1",
            panelCount = 2,
            panelInstallationAmount = BigDecimal("40.015"),
            baseInstallationAmount = BigDecimal("10.00"),
            roofAdjustmentPercent = BigDecimal("12.50"),
            roofAdjustmentAmount = BigDecimal("6.251875"),
            backupInstallationPowerKw = BigDecimal("4.5"),
            backupInstallationAmount = BigDecimal("30.00"),
            groundingAmount = BigDecimal("10.00"),
            calculatedCost = BigDecimal("82.345"),
            originalAmount = BigDecimal("96.266875"),
            discountAmount = BigDecimal("0.001"),
            finalAmount = BigDecimal("96.265875"),
            policyVersion = "v1",
            createdBy = "admin-1"
        )

        val restored = original.toRoomEntity().toDomain()

        assertEquals(original, restored)
        assertEquals(original.finalAmount.scale(), restored.finalAmount.scale())
    }

    @Test
    fun consumableEstimate_roundTripsQuantityAndCostExactly() {
        val original = ConsumableEstimate(
            id = "estimate-1",
            reservationId = "job-1",
            productId = "product-1",
            description = "Cable",
            quantity = BigDecimal("1.500"),
            unit = "m",
            estimatedUnitCost = BigDecimal("2.3500"),
            notes = "Previsión"
        )

        assertEquals(original, original.toRoomEntity().toDomain())
    }

    @Test
    fun customerProvidedMaterial_roundTripsWithoutBecomingRealConsumption() {
        val original = CustomerProvidedMaterial(
            id = "customer-material-1",
            reservationId = "job-1",
            consumableEstimateId = "estimate-1",
            productId = "product-1",
            description = "Cable",
            quantity = BigDecimal("5.00"),
            unit = "m",
            recordedBy = "admin-1",
            notes = "Aportado por cliente"
        )

        assertEquals(original, original.toRoomEntity().toDomain())
    }
}
