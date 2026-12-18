package com.danielitocode.facturador.features.reservations.ui.model

import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus

data class CancelUiState(
    val status: ReservationStatus = ReservationStatus.PENDING,
    val reason: String = "",
    val customerCharge: String = "0",
    val notes: String = "",
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val expanded: Boolean = false,
    val hasCancelPermission: Boolean = false
) {
    val canCancel: Boolean
        get() = hasCancelPermission && !isSaving &&
            status != ReservationStatus.COMPLETED &&
            status != ReservationStatus.CANCELLED &&
            reason.isNotBlank()

    val customerChargeValue: Double
        get() = customerCharge.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
}
