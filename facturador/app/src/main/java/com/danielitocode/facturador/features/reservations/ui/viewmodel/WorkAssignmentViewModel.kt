package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.reservations.domain.entities.OperationalUser
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.AssignEngineerUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationByIdUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetWorkAssignmentHistoryUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ListOperationalUsersUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SetWorkOperatorUseCase
import com.danielitocode.facturador.features.reservations.ui.model.WorkAssignmentUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WorkAssignmentViewModel(
    private val reservationId: String,
    private val getReservation: GetReservationByIdUseCase,
    private val listUsers: ListOperationalUsersUseCase,
    private val getHistory: GetWorkAssignmentHistoryUseCase,
    private val assignEngineer: AssignEngineerUseCase,
    private val setOperator: SetWorkOperatorUseCase,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkAssignmentUiState())
    val uiState: StateFlow<WorkAssignmentUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val user = getSessionUser().getOrNull()
            val isAdmin = user?.let { it.isActive && it.role == UserRole.ADMIN } == true &&
                hasJobActionPermission("jobs.assign_engineer")
            val job = getReservation(reservationId)
            if (job.isFailure) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = job.exceptionOrNull()?.message)
                }
                return@launch
            }

            // El Ingeniero solo administra operadores de trabajos bajo su responsabilidad.
            val accessResult = getWorkAccess(reservationId)
            val access = accessResult.getOrNull()
            val isEngineer = user?.let {
                it.isActive && it.role == UserRole.ENGINEER &&
                    access?.canManageLabor(it.id) == true &&
                    hasJobActionPermission("jobs.assign_operators")
            } == true

            val usersResult: Result<List<OperationalUser>> = when {
                isAdmin -> listUsers("engineer")
                isEngineer -> listUsers("operator")
                else -> Result.success(emptyList())
            }
            val operatorUsersResult = if (isAdmin) listUsers("operator") else usersResult
            val historyResult = getHistory(reservationId)
            val users = usersResult.getOrNull().orEmpty()
            val operatorUsers = operatorUsersResult.getOrNull().orEmpty()
            val history = historyResult.getOrNull().orEmpty()
            val activeIds = linkedSetOf<String>()
            history.sortedBy { it.createdAt }.forEach { event ->
                when (event.eventType) {
                    "operator_assigned" -> activeIds.add(event.targetUserId)
                    "operator_removed" -> activeIds.remove(event.targetUserId)
                }
            }
            val operators = operatorUsers.filter { it.id in activeIds }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isAdmin = isAdmin,
                    isEngineer = isEngineer,
                    assignedEngineerId = job.getOrThrow().assignedTo,
                    availableUsers = users,
                    activeOperators = operators,
                    history = history,
                    errorMessage = usersResult.exceptionOrNull()?.message
                        ?: operatorUsersResult.exceptionOrNull()?.message
                        ?: historyResult.exceptionOrNull()?.message
                        ?: accessResult.exceptionOrNull()?.message
                )
            }
        }
    }

    fun assignEngineer(engineerId: String?) {
        if (!_uiState.value.isAdmin || _uiState.value.isSaving) return
        viewModelScope.launch {
            if (!hasJobActionPermission("jobs.assign_engineer")) {
                _uiState.update { it.copy(errorMessage = "Permiso jobs.assign_engineer requerido.") }
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            assignEngineer(reservationId, engineerId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            successMessage = "Ingeniero responsable actualizado",
                            assignedEngineerId = engineerId,
                            activeOperators = emptyList()
                        )
                    }
                    load()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = error.message ?: "No se pudo asignar Ingeniero")
                    }
                }
        }
    }

    fun setOperator(operatorId: String, assigned: Boolean) {
        if (!_uiState.value.isEngineer || _uiState.value.isSaving) return
        viewModelScope.launch {
            if (!hasJobActionPermission("jobs.assign_operators")) {
                _uiState.update { it.copy(errorMessage = "Permiso jobs.assign_operators requerido.") }
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            setOperator(reservationId, operatorId, assigned)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            successMessage = if (assigned) "Operador asignado" else "Operador retirado"
                        )
                    }
                    load()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = error.message ?: "No se pudo actualizar asignación")
                    }
                }
        }
    }
}
