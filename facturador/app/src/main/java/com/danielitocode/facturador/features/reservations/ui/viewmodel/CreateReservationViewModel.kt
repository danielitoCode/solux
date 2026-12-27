package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.reservations.domain.repository.CreateReservationInput
import com.danielitocode.facturador.features.reservations.domain.usecases.CreateReservationUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.time.LocalDate

data class CreateReservationUiState(
    val customerName: String = "",
    val customerEmail: String = "",
    val customerPhone: String = "",
    val serviceCategory: String = "",
    val preferredDate: String = "",
    val preferredTimeSlot: String = "morning",
    val address: String = "",
    val notes: String = "",
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

class CreateReservationViewModel(
    private val createReservation: CreateReservationUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(CreateReservationUiState())
    val uiState: StateFlow<CreateReservationUiState> = _uiState.asStateFlow()

    fun onCustomerName(value: String) = update { copy(customerName = value) }
    fun onCustomerEmail(value: String) = update { copy(customerEmail = value) }
    fun onCustomerPhone(value: String) = update { copy(customerPhone = value) }
    fun onServiceCategory(value: String) = update { copy(serviceCategory = value) }
    fun onPreferredDate(value: String) = update { copy(preferredDate = value) }
    fun onPreferredTimeSlot(value: String) = update { copy(preferredTimeSlot = value) }
    fun onAddress(value: String) = update { copy(address = value) }
    fun onNotes(value: String) = update { copy(notes = value) }

    private inline fun update(crossinline transform: CreateReservationUiState.() -> CreateReservationUiState) {
        _uiState.update { it.transform().copy(errorMessage = null) }
    }

    fun save(onCreated: (String) -> Unit) {
        val form = _uiState.value
        if (form.isSaving) return
        val validDate = runCatching { LocalDate.parse(form.preferredDate.trim()) }.isSuccess
        if (!validDate) {
            _uiState.update { it.copy(errorMessage = "Fecha inválida. Usa formato AAAA-MM-DD.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = createReservation(
                CreateReservationInput(
                    id = UUID.randomUUID().toString(),
                    customerName = form.customerName.trim(),
                    customerEmail = form.customerEmail.trim(),
                    customerPhone = form.customerPhone.trim(),
                    serviceCategory = form.serviceCategory.trim(),
                    preferredDate = form.preferredDate.trim(),
                    preferredTimeSlot = form.preferredTimeSlot.trim(),
                    address = form.address.trim(),
                    notes = form.notes.trim().ifBlank { null }
                )
            )
            result.onSuccess { write ->
                onCreated(write.data.id)
            }.onFailure { error ->
                _uiState.update { it.copy(errorMessage = error.message ?: "No se pudo crear la reserva") }
            }
            _uiState.update { it.copy(isSaving = false) }
        }
    }
}
