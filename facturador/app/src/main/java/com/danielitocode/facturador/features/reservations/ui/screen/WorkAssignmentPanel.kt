package com.danielitocode.facturador.features.reservations.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.ui.viewmodel.WorkAssignmentViewModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun WorkAssignmentPanel(
    reservationId: String,
    modifier: Modifier = Modifier,
    viewModel: WorkAssignmentViewModel = koinViewModel(parameters = { parametersOf(reservationId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }

    if (!state.canManage) return

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Asignaciones del trabajo", style = MaterialTheme.typography.titleMedium)

            if (state.isLoading) {
                CircularProgressIndicator()
            } else if (state.isAdmin) {
                val engineer = state.availableUsers.firstOrNull { it.id == state.assignedEngineerId }
                Text("Ingeniero responsable: ${engineer?.fullName ?: "Sin asignar"}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { expanded = true }, enabled = !state.isSaving) {
                        Text(if (engineer == null) "Asignar Ingeniero" else "Reasignar")
                    }
                    if (engineer != null) {
                        TextButton(
                            onClick = { viewModel.assignEngineer(null) },
                            enabled = !state.isSaving
                        ) { Text("Retirar") }
                    }
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    state.availableUsers.forEach { user ->
                        DropdownMenuItem(
                            text = { Text(user.fullName) },
                            onClick = {
                                expanded = false
                                viewModel.assignEngineer(user.id)
                            }
                        )
                    }
                }
                Text("Operadores asignados")
                if (state.activeOperators.isEmpty()) {
                    Text("Sin operadores asignados", style = MaterialTheme.typography.bodySmall)
                }
                state.activeOperators.forEach { operator ->
                    Text(operator.fullName, style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Text("Operadores asignados")
                if (state.activeOperators.isEmpty()) {
                    Text("Sin operadores asignados", style = MaterialTheme.typography.bodySmall)
                }
                state.activeOperators.forEach { operator ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(operator.fullName, modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = { viewModel.setOperator(operator.id, false) },
                            enabled = !state.isSaving
                        ) { Text("Retirar") }
                    }
                }
                Button(
                    onClick = { expanded = true },
                    enabled = !state.isSaving && state.availableUsers.any { candidate ->
                        state.activeOperators.none { it.id == candidate.id }
                    }
                ) { Text("Asignar operador") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    state.availableUsers.filter { candidate ->
                        state.activeOperators.none { it.id == candidate.id }
                    }.forEach { operator ->
                        DropdownMenuItem(
                            text = { Text(operator.fullName) },
                            onClick = {
                                expanded = false
                                viewModel.setOperator(operator.id, true)
                            }
                        )
                    }
                }
            }

            state.history.take(6).forEach { event ->
                val action = when (event.eventType) {
                    "engineer_assigned" -> "Ingeniero asignado"
                    "engineer_removed" -> "Ingeniero retirado"
                    "operator_assigned" -> "Operador asignado"
                    "operator_removed" -> "Operador retirado"
                    else -> event.eventType
                }
                Text(
                    "$action: ${event.targetName} · ${event.actorName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            state.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            state.successMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
