package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.usecases.CancelJobUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationByIdUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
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
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(JobDetailUiState())
    val uiState: StateFlow<JobDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            getById(jobId)
                .onSuccess { job ->
                    val user = getSessionUser().getOrNull()
                    val workAccess = getWorkAccess(jobId).getOrNull()
                    val isEngineer = user?.let {
                        it.isActive && it.role == UserRole.ENGINEER &&
                            workAccess?.canManageLabor(it.id) == true
                    } == true
                    val canWriteStatus = hasJobActionPermission("jobs.status.write")
                    val canEditBudget = user?.let {
                        it.isActive && it.role == UserRole.ENGINEER &&
                            workAccess?.canManageLabor(it.id) == true
                    } == true && (
                        hasJobActionPermission("jobs.budget.write") &&
                            (hasJobActionPermission("jobs.labor.write") ||
                                hasJobActionPermission("jobs.forecast.write"))
                    )
                    val canEditConsumables = user?.let {
                        it.isActive && it.role == UserRole.OPERATOR &&
                            workAccess?.canEditConsumables(it.id) == true
                    } == true && hasJobActionPermission("jobs.consumption.write")
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEngineer = isEngineer,
                            canEditConsumables = canEditConsumables,
                            canEditBudget = canEditBudget,
                            canWriteStatus = canWriteStatus,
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
        if (!_uiState.value.isEngineer || !_uiState.value.canWriteStatus) return
        _uiState.update { it.copy(notesDraft = value) }
    }

    fun saveNotes() {
        if (!_uiState.value.isEngineer || !_uiState.value.canWriteStatus) return
        val notes = _uiState.value.notesDraft
        viewModelScope.launch {
            if (!hasJobActionPermission("jobs.status.write")) return@launch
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
        if (!_uiState.value.isEngineer || !hasJobActionPermission("jobs.status.write")) return
        viewModelScope.launch {
            if (!hasJobActionPermission("jobs.status.write")) return@launch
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
        if (!_uiState.value.isEngineer || !hasJobActionPermission("jobs.cancel")) return
        viewModelScope.launch {
            if (!hasJobActionPermission("jobs.cancel")) return@launch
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
