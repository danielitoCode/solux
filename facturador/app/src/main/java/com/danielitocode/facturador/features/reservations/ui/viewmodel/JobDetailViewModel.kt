package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.usecases.CancelJobUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationByIdUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.UpdateJobCriteriaUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.UpdateReservationStatusUseCase
import com.danielitocode.facturador.features.reservations.ui.model.JobDetailUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class JobDetailViewModel(
    private val jobId: String,
    private val getById: GetReservationByIdUseCase,
    private val updateStatus: UpdateReservationStatusUseCase,
    private val updateCriteria: UpdateJobCriteriaUseCase,
    private val cancelJob: CancelJobUseCase,
    private val getSessionUser: GetSessionUserUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(JobDetailUiState())
    val uiState: StateFlow<JobDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val user = getSessionUser().getOrNull()
            val isEngineer = user?.let { it.isActive && it.role == UserRole.ENGINEER } == true
            val canEditConsumables = user?.let {
                it.isActive && (it.role == UserRole.ENGINEER || it.role == UserRole.OPERATOR)
            } == true
            _uiState.update {
                it.copy(isEngineer = isEngineer, canEditConsumables = canEditConsumables)
            }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            getById(jobId)
                .onSuccess { job ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            job = job,
                            notesDraft = job.notes.orEmpty(),
                            errorMessage = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "No se pudo cargar el trabajo"
                        )
                    }
                }
        }
    }

    fun onNotesChange(value: String) {
        if (!_uiState.value.isEngineer) return
        _uiState.update { it.copy(notesDraft = value) }
    }

    fun saveNotes() {
        if (!_uiState.value.isEngineer) return
        val notes = _uiState.value.notesDraft
        viewModelScope.launch {
            _uiState.update {
                it.copy(isSaving = true, errorMessage = null, successMessage = null)
            }
            updateCriteria(id = jobId, notes = notes)
                .onSuccess { job ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            job = job,
                            notesDraft = job.notes.orEmpty(),
                            successMessage = "Notas guardadas"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "No se pudieron guardar las notas"
                        )
                    }
                }
        }
    }

    fun changeStatus(status: ReservationStatus) {
        if (!_uiState.value.isEngineer) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isSaving = true, errorMessage = null, successMessage = null)
            }
            updateStatus(jobId, status)
                .onSuccess { write ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            job = write.data,
                            successMessage = write.message(
                                synced = "Estado actualizado",
                                queuedMsg = "Estado actualizado en el dispositivo. Se sincronizará al tener red."
                            )
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "No se pudo cambiar el estado"
                        )
                    }
                }
        }
    }

    fun cancel(reason: String? = null) {
        if (!_uiState.value.isEngineer) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isSaving = true, errorMessage = null, successMessage = null)
            }
            cancelJob(jobId, reason)
                .onSuccess { job ->
                    _uiState.update { it.copy(isSaving = false, job = job) }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "No se pudo cancelar"
                        )
                    }
                }
        }
    }
}
