package com.danielitocode.facturador.features.reservations.ui.screen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.ui.model.labelEs
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobDetailViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun JobDetailRoute(
    jobId: String,
    onBack: () -> Unit,
    viewModel: JobDetailViewModel = koinViewModel(parameters = { parametersOf(jobId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    JobDetailScreen(
        isLoading = state.isLoading,
        isSaving = state.isSaving,
        job = state.job,
        notesDraft = state.notesDraft,
        errorMessage = state.errorMessage,
        successMessage = state.successMessage,
        onNotesChange = viewModel::onNotesChange,
        onSaveNotes = viewModel::saveNotes,
        onChangeStatus = viewModel::changeStatus,
        onRetry = viewModel::load,
        onJobMutated = viewModel::load,
        onBack = onBack
    )
}

@Composable
fun JobDetailScreen(
    isLoading: Boolean,
    isSaving: Boolean,
    job: Reservation?,
    notesDraft: String,
    errorMessage: String?,
    successMessage: String? = null,
    onNotesChange: (String) -> Unit,
    onSaveNotes: () -> Unit,
    onChangeStatus: (ReservationStatus) -> Unit,
    onRetry: () -> Unit,
    onJobMutated: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        isLoading -> {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        job == null -> {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(errorMessage ?: "Trabajo no encontrado")
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onRetry) { Text("Reintentar") }
                    TextButton(onClick = onBack) { Text("Volver") }
                }
            }
        }

        else -> {
            val terminal = job.status == ReservationStatus.COMPLETED ||
                job.status == ReservationStatus.CANCELLED

            Column(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(job.trackingCode, style = MaterialTheme.typography.headlineSmall)
                Text(
                    job.status.labelEs(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                DetailRow("Cliente", job.customerName)
                DetailRow("Teléfono", job.customerPhone.ifBlank { "—" })
                DetailRow("Email", job.customerEmail.ifBlank { "—" })
                DetailRow("Dirección", job.address.ifBlank { "—" })
                DetailRow("Servicio", job.serviceCategory.ifBlank { "—" })
                DetailRow(
                    "Agenda",
                    listOf(job.preferredDate, job.preferredTimeSlot)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                        .ifBlank { "—" }
                )
                DetailRow("Origen / intent", "${job.source} · ${job.intent}")

                Text("Estado", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ReservationStatus.PENDING,
                        ReservationStatus.CONFIRMED,
                        ReservationStatus.IN_PROGRESS
                    ).forEach { status ->
                        FilterChip(
                            selected = job.status == status,
                            onClick = { onChangeStatus(status) },
                            enabled = !isSaving && !terminal,
                            label = { Text(status.labelEs()) }
                        )
                    }
                    if (job.status == ReservationStatus.COMPLETED) {
                        FilterChip(
                            selected = true,
                            onClick = {},
                            enabled = false,
                            label = { Text(ReservationStatus.COMPLETED.labelEs()) }
                        )
                    }
                    if (job.status == ReservationStatus.CANCELLED) {
                        FilterChip(
                            selected = true,
                            onClick = {},
                            enabled = false,
                            label = { Text(ReservationStatus.CANCELLED.labelEs()) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notesDraft,
                    onValueChange = onNotesChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Notas / criterios") },
                    minLines = 3,
                    enabled = !isSaving && !terminal
                )

                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                }
                if (successMessage != null) {
                    Text(successMessage, color = MaterialTheme.colorScheme.primary)
                }

                Button(
                    onClick = onSaveNotes,
                    enabled = !isSaving && !terminal
                ) {
                    Text("Guardar notas")
                }

                if (!terminal) {
                    JobMaterialsPanel(reservationId = job.id)
                }

                JobCloseoutPanel(
                    reservationId = job.id,
                    status = job.status,
                    onClosed = onJobMutated
                )

                JobCancelPanel(
                    reservationId = job.id,
                    status = job.status,
                    onCancelled = onJobMutated
                )

                TextButton(onClick = onBack) { Text("Cerrar detalle") }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
