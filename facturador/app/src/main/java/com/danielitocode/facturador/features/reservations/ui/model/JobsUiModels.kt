package com.danielitocode.facturador.features.reservations.ui.model

import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus

data class JobsListUiState(
    val isLoading: Boolean = true,
    val items: List<Reservation> = emptyList(),
    val errorMessage: String? = null,
    val isRefreshing: Boolean = false,
    val canCreateReservation: Boolean = false
)

data class JobDetailUiState(
    val isLoading: Boolean = true,
    val isEngineer: Boolean = false,
    val canEditConsumables: Boolean = false,
    val canEditBudget: Boolean = false,
    val canWriteStatus: Boolean = false,
    val job: Reservation? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val isSaving: Boolean = false,
    val notesDraft: String = ""
)

fun ReservationStatus.labelEs(): String = when (this) {
    ReservationStatus.PENDING -> "Pendiente"
    ReservationStatus.CONFIRMED -> "Confirmado"
    ReservationStatus.IN_PROGRESS -> "En curso"
    ReservationStatus.COMPLETED -> "Completado"
    ReservationStatus.CANCELLED -> "Cancelado"
}
