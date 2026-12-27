package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.exchange.domain.usecases.GetFreshExchangeUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.CloseJobUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetJobCloseoutDataUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationByIdUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
import com.danielitocode.facturador.features.reservations.ui.model.CloseoutUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class JobCloseoutViewModel(
    private val reservationId: String,
    private val initialStatus: ReservationStatus,
    private val getCloseoutData: GetJobCloseoutDataUseCase,
    private val getReservationById: GetReservationByIdUseCase,
    private val closeJob: CloseJobUseCase,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getFreshExchange: GetFreshExchangeUseCase,
    private val onClosed: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(CloseoutUiState(status = initialStatus, hasClosePermission = hasJobActionPermission("jobs.close")))
    val uiState: StateFlow<CloseoutUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    private suspend fun isEngineer(): Boolean {
        val user = getSessionUser().getOrNull() ?: return false
        if (!user.isActive || user.role != UserRole.ENGINEER) return false
        if (!hasJobActionPermission("jobs.close")) return false
        return getWorkAccess(reservationId).getOrNull()
            ?.canManageLabor(user.id) == true
    }

    fun updateStatus(status: ReservationStatus) {
        _uiState.update { it.copy(status = status, materialsConfirmed = false) }
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    materialsConfirmed = false,
                    hasClosePermission = hasJobActionPermission("jobs.close"),
                    errorMessage = null
                )
            }
            val rate = getFreshExchange().getOrNull()
            _uiState.update { it.copy(
                currentExchangeRate = rate?.usdReference?.toDouble(),
                currentExchangeRateAt = rate?.updatedAt,
                errorMessage = if (rate == null && it.closeout == null) "Tasa USD/CUP no disponible. El cierre requiere conexión y tasa vigente." else it.errorMessage
            ) }
            val reservation = getReservationById(reservationId).getOrNull()
            _uiState.update { it.copy(reservation = reservation) }
            getCloseoutData(reservationId)
                .onSuccess { preview ->
                    val closed = preview.closeout
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            preview = preview,
                            laborCharge = closed?.laborCharge?.toString() ?: it.laborCharge,
                            otherCharge = closed?.otherCharge?.toString() ?: it.otherCharge,
                            notes = closed?.notes ?: it.notes,
                            errorMessage = if (rate == null && closed == null) "Tasa USD/CUP no disponible. El cierre requiere conexión y tasa vigente." else null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "No se pudo cargar el cierre"
                        )
                    }
                }
        }
    }

    fun onLaborChargeChange(value: String) =
        _uiState.update { it.copy(laborCharge = value, errorMessage = null, successMessage = null) }

    fun onOtherChargeChange(value: String) =
        _uiState.update { it.copy(otherCharge = value, errorMessage = null, successMessage = null) }

    fun onNotesChange(value: String) =
        _uiState.update { it.copy(notes = value) }

    fun onMaterialsConfirmedChange(confirmed: Boolean) =
        _uiState.update { it.copy(materialsConfirmed = confirmed, errorMessage = null) }

    fun submitClose() {
        val state = _uiState.value
        if (!state.canSubmitClose) return

        viewModelScope.launch {
            if (!isEngineer()) {
                _uiState.update {
                    it.copy(errorMessage = "Permiso denegado: solo Ingeniero responsable puede cerrar trabajos.")
                }
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            val exchange = getFreshExchange().getOrElse { error ->
                _uiState.update { it.copy(isSaving = false, errorMessage = "Tasa USD/CUP no disponible: ${error.message}") }
                return@launch
            }
            closeJob(
                reservationId = reservationId,
                laborCharge = state.laborChargeValue,
                otherCharge = state.otherChargeValue,
                notes = state.notes,
                materialsConfirmed = state.materialsConfirmed,
                exchangeRate = exchange.usdReference.toDouble(),
                exchangeRateAt = java.time.Instant.now().toString(),
                exchangeRateSource = exchange.source
            ).onSuccess { write ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        status = ReservationStatus.COMPLETED,
                        successMessage = write.message(
                            synced = "Trabajo cerrado. Cargo de cliente registrado; no implica cobro.",
                            queuedMsg = "Cierre guardado en el dispositivo. Se sincronizará al tener red."
                        )
                    )
                }
                if (!write.queued) {
                    load()
                    onClosed()
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = error.message ?: "No se pudo cerrar el trabajo"
                    )
                }
            }
        }
    }
}
