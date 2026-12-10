package com.danielitocode.facturador.features.reservations.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.ui.model.CancelUiState
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobCancelViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun JobCancelPanel(
    reservationId: String,
    status: ReservationStatus,
    onCancelled: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JobCancelViewModel = koinViewModel(
        parameters = { parametersOf(reservationId, status, onCancelled) }
    )
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(status) {
        viewModel.updateStatus(status)
    }

    CancelPanelContent(
        state = state,
        onToggle = viewModel::toggleExpanded,
        onReasonChange = viewModel::onReasonChange,
        onCustomerChargeChange = viewModel::onCustomerChargeChange,
        onNotesChange = viewModel::onNotesChange,
        onSubmit = viewModel::submit,
        modifier = modifier
    )
}

@Composable
private fun CancelPanelContent(
    state: CancelUiState,
    onToggle: () -> Unit,
    onReasonChange: (String) -> Unit,
    onCustomerChargeChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.status == ReservationStatus.COMPLETED || state.status == ReservationStatus.CANCELLED) {
        if (state.successMessage != null) {
            Text(
                state.successMessage,
                color = MaterialTheme.colorScheme.primary,
                modifier = modifier.padding(vertical = 8.dp)
            )
        }
        return
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cancelación financiera", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "RPC atómica: cargo al cliente (opcional) + estado Cancelado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onToggle, enabled = !state.isSaving) {
                    Text(if (state.expanded) "Ocultar" else "Cancelar trabajo")
                }
            }

            if (state.expanded) {
                OutlinedTextField(
                    value = state.reason,
                    onValueChange = onReasonChange,
                    label = { Text("Motivo (obligatorio)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !state.isSaving
                )
                OutlinedTextField(
                    value = state.customerCharge,
                    onValueChange = onCustomerChargeChange,
                    label = { Text("Cargo al cliente (USD)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !state.isSaving,
                    supportingText = {
                        Text("0 si no hay cargo. El cobro se registra en Finanzas.")
                    }
                )
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = onNotesChange,
                    label = { Text("Notas adicionales") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    enabled = !state.isSaving
                )

                Button(
                    onClick = onSubmit,
                    enabled = state.canCancel,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                    } else {
                        Text("Confirmar cancelación financiera")
                    }
                }
            }

            if (state.errorMessage != null) {
                Text(state.errorMessage, color = MaterialTheme.colorScheme.error)
            }
            if (state.successMessage != null) {
                Text(state.successMessage, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
