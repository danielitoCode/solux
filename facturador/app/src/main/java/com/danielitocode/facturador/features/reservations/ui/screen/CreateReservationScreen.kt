package com.danielitocode.facturador.features.reservations.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.ui.viewmodel.CreateReservationViewModel
import com.danielitocode.facturador.ui.foundation.SoluxBackdrop
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import com.danielitocode.facturador.ui.foundation.SoluxTextField
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CreateReservationRoute(
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    viewModel: CreateReservationViewModel = koinViewModel()
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val busy = state.isSaving

    Box(Modifier.fillMaxSize()) {
        SoluxBackdrop()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp + bottom),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalIconButton(
                    onClick = onBack,
                    enabled = !busy,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
                Column {
                    Text("Nueva reserva", style = MaterialTheme.typography.titleLarge)
                    Text("Creación operativa desde Android", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SoluxStaggered(index = 1) {
                SoluxPanelCard(title = "Datos del cliente", icon = Icons.Filled.PersonAdd) {
                    SoluxTextField(value = state.customerName, onValueChange = viewModel::onCustomerName, label = "Nombre del cliente")
                    SoluxTextField(value = state.customerEmail, onValueChange = viewModel::onCustomerEmail, label = "Correo electrónico")
                    SoluxTextField(value = state.customerPhone, onValueChange = viewModel::onCustomerPhone, label = "Teléfono")
                }
            }

            SoluxStaggered(index = 2) {
                SoluxPanelCard(title = "Datos del servicio", icon = Icons.Filled.CalendarMonth) {
                    SoluxTextField(value = state.serviceCategory, onValueChange = viewModel::onServiceCategory, label = "Tipo de servicio")
                    SoluxTextField(value = state.preferredDate, onValueChange = viewModel::onPreferredDate, label = "Fecha (AAAA-MM-DD)")
                    SoluxTextField(value = state.preferredTimeSlot, onValueChange = viewModel::onPreferredTimeSlot, label = "Horario (morning / afternoon / evening)")
                    SoluxTextField(value = state.address, onValueChange = viewModel::onAddress, label = "Dirección")
                    SoluxTextField(
                        value = state.notes,
                        onValueChange = viewModel::onNotes,
                        label = "Notas",
                        singleLine = false,
                        minLines = 3
                    )
                }
            }

            SoluxMessageBanner(error = state.errorMessage, success = null)
            SoluxSubmitButton(
                text = if (busy) "Creando reserva…" else "Crear reserva",
                onClick = { viewModel.save(onCreated) },
                enabled = !busy,
                isLoading = busy,
                leadingIcon = Icons.Filled.PersonAdd
            )
        }
    }
}
