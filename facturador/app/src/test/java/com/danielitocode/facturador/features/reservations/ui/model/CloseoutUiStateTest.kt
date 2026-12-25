package com.danielitocode.facturador.features.reservations.ui.model

import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import java.math.BigDecimal
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloseoutUiStateTest {

    @Test
    fun closeoutRequiresExplicitMaterialConfirmation() {
        val preview = CloseoutPreview(
            materials = emptyList(),
            labor = emptyList(),
            closeout = null
        )
        val state = CloseoutUiState(
            isLoading = false,
            preview = preview,
            status = ReservationStatus.IN_PROGRESS,
            hasClosePermission = true,
            currentExchangeRate = 300.0,
            currentExchangeRateAt = "2026-12-13T11:58:00Z"
        )

        assertTrue(state.canClose)
        assertFalse(state.canSubmitClose)
        assertTrue(state.copy(materialsConfirmed = true).canSubmitClose)
    }

    @Test
    fun realMaterialConsumptionIsConvertedToUsdUsingClosingRate() {
        val preview = CloseoutPreview(
            materials = listOf(ReservationMaterialLine(id = "m1", productName = "Cable", unit = "m", quantity = 2.0, unitCost = 300.0)),
            labor = listOf(com.danielitocode.facturador.features.reservations.domain.entities.JobLaborLine("Instalación", 1.0, 20.0, "pending")),
            closeout = null
        )
        val state = CloseoutUiState(
            isLoading = false,
            preview = preview,
            status = ReservationStatus.IN_PROGRESS,
            hasClosePermission = true,
            materialsConfirmed = true,
            laborCharge = "50",
            otherCharge = "10",
            currentExchangeRate = 300.0,
            currentExchangeRateAt = "2026-12-13T11:58:00Z"
        )
        assertEquals(62.0, state.totalCharge, 0.001)
        assertEquals(40.0, state.margin, 0.001)
    }

    @Test
    fun customerProvidedMaterialsAreExcludedFromSoluxMaterialCost() {
        val preview = CloseoutPreview(
            materials = listOf(
                ReservationMaterialLine(
                    id = "real-1",
                    productName = "Cable Solux",
                    unit = "m",
                    quantity = 2.0,
                    unitCost = 3.0
                )
            ),
            labor = emptyList(),
            closeout = null,
            customerMaterials = listOf(
                CustomerProvidedMaterial(
                    id = "client-1",
                    reservationId = "job-1",
                    consumableEstimateId = null,
                    productId = null,
                    description = "Cable cliente",
                    quantity = BigDecimal("50"),
                    unit = "m",
                    recordedBy = "user-1"
                )
            )
        )

        assertTrue(preview.materialCost == 6.0)
        assertTrue(preview.materialsCharge == 6.0)
    }

    @Test
    fun closeoutCannotBeSubmittedWithoutLoadedConsumption() {
        val state = CloseoutUiState(
            isLoading = false,
            preview = null,
            status = ReservationStatus.IN_PROGRESS,
            materialsConfirmed = true
        )

        assertFalse(state.canClose)
        assertFalse(state.canSubmitClose)
    }

    @Test
    fun closeoutCannotBeSubmittedWhenNotInProgress() {
        val state = CloseoutUiState(
            isLoading = false,
            preview = CloseoutPreview(emptyList(), emptyList(), null),
            status = ReservationStatus.COMPLETED,
            materialsConfirmed = true
        )

        assertFalse(state.canClose)
        assertFalse(state.canSubmitClose)
    }
}
