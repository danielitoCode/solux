package com.danielitocode.facturador.features.reservations.ui.model

import com.danielitocode.facturador.features.reservations.domain.entities.OperationalUser
import com.danielitocode.facturador.features.reservations.domain.entities.WorkAssignmentEvent

data class WorkAssignmentUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isAdmin: Boolean = false,
    val isEngineer: Boolean = false,
    val assignedEngineerId: String? = null,
    val availableUsers: List<OperationalUser> = emptyList(),
    val activeOperators: List<OperationalUser> = emptyList(),
    val history: List<WorkAssignmentEvent> = emptyList(),
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val canManage: Boolean get() = isAdmin || isEngineer
}
