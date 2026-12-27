package com.danielitocode.facturador.features.reservations.ui.model

import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.JobCloseout
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus

data class CloseoutUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val preview: CloseoutPreview? = null,
    val reservation: Reservation? = null,
    val laborCharge: String = "0",
    val otherCharge: String = "0",
    val notes: String = "",
    val materialsConfirmed: Boolean = false,
    val hasClosePermission: Boolean = false,
    val status: ReservationStatus = ReservationStatus.PENDING,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val currentExchangeRate: Double? = null,
    val currentExchangeRateAt: String? = null
) {
    val closeout: JobCloseout? get() = preview?.closeout
    val isClosed: Boolean get() = closeout != null
    val canClose: Boolean
        get() = hasClosePermission && !isLoading && !isSaving && preview != null && !isClosed && status == ReservationStatus.IN_PROGRESS
    val canSubmitClose: Boolean get() = canClose && materialsConfirmed && currentExchangeRate?.let { it > 0.0 } == true && !currentExchangeRateAt.isNullOrBlank()
    val canGenerateInvoice: Boolean
        get() = !isLoading && !isSaving && reservation != null && preview != null && closeout?.let {
            !it.materialsConfirmedAt.isNullOrBlank() && it.exchangeRate?.let { rate -> rate > 0.0 } == true &&
                !it.exchangeRateAt.isNullOrBlank() && it.exchangeRateSource == "DIRECTORIO_CUBANO"
        } == true

    val laborChargeValue: Double get() = laborCharge.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val otherChargeValue: Double get() = otherCharge.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val materialCost: Double get() = preview?.materialCost ?: 0.0
    val materialsCharge: Double get() = preview?.materialsCharge ?: 0.0
    val laborCost: Double get() = preview?.laborCost ?: 0.0
    val totalCharge: Double
        get() = preview?.copy(exchangeRate = currentExchangeRate)?.totalCharge(laborChargeValue, otherChargeValue) ?: 0.0
    val margin: Double
        get() = preview?.copy(exchangeRate = currentExchangeRate)?.margin(laborChargeValue, otherChargeValue) ?: 0.0
}
