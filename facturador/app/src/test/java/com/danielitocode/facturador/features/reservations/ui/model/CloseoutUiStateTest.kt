package com.danielitocode.facturador.features.reservations.ui.model

import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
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
            status = ReservationStatus.IN_PROGRESS
        )

        assertTrue(state.canClose)
        assertFalse(state.canSubmitClose)
        assertTrue(state.copy(materialsConfirmed = true).canSubmitClose)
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
