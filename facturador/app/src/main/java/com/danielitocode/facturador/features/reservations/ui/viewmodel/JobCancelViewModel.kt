package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.usecases.CancelJobFinancialUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
import com.danielitocode.facturador.features.reservations.ui.model.CancelUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class JobCancelViewModel(
    private val reservationId: String,
    private val initialStatus: ReservationStatus,
    private val cancelFinancial: CancelJobFinancialUseCase,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val onCancelled: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(CancelUiState(status = initialStatus, hasCancelPermission = hasJobActionPermission("jobs.cancel")))
    val uiState: StateFlow<CancelUiState> = _uiState.asStateFlow()

    private suspend fun isEngineer(): Boolean {
        val user = getSessionUser().getOrNull() ?: return false
        if (!user.isActive || user.role != UserRole.ENGINEER) return false
        if (!hasJobActionPermission("jobs.cancel")) return false
        return getWorkAccess(reservationId).getOrNull()
            ?.canManageLabor(user.id) == true
    }

    fun updateStatus(status: ReservationStatus) {
        _uiState.update { it.copy(status = status) }
    }

    fun toggleExpanded() {
        _uiState.update { it.copy(expanded = !it.expanded, errorMessage = null) }
    }

    fun onReasonChange(value: String) {
        _uiState.update { it.copy(reason = value, errorMessage = null) }
    }

    fun onCustomerChargeChange(value: String) {
        _uiState.update { it.copy(customerCharge = value, errorMessage = null) }
    }

    fun onNotesChange(value: String) {
        _uiState.update { it.copy(notes = value) }
    }

    fun submit() {
        val state = _uiState.value
        if (!state.canCancel) return

        viewModelScope.launch {
            if (!isEngineer()) {
                _uiState.update {
                    it.copy(errorMessage = "Permiso denegado: solo Ingeniero responsable puede cancelar trabajos.")
                }
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            cancelFinancial(
                reservationId = reservationId,
                customerCharge = state.customerChargeValue,
                reason = state.reason,
                notes = state.notes
            ).onSuccess { write ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        status = ReservationStatus.CANCELLED,
                        expanded = false,
                        successMessage = write.message(
                            synced = "Trabajo cancelado. Ref.: ${write.data.take(8)}",
                            queuedMsg = "Cancelación guardada en el dispositivo. Se sincronizará al tener red."
                        )
                    )
                }
                if (!write.queued) onCancelled()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = error.message ?: "No se pudo cancelar el trabajo"
                    )
                }
            }
        }
    }
}
