package com.danielitocode.facturador.features.finance.ui.screen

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.finance.ui.viewmodel.ChargeDetailViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ChargeDetailRoute(
    chargeId: String,
    onBack: () -> Unit,
    viewModel: ChargeDetailViewModel = koinViewModel(parameters = { parametersOf(chargeId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val money = remember { NumberFormat.getCurrencyInstance(Locale("es", "US")) }

    when {
        state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        state.charge == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.errorMessage ?: "Cargo no encontrado")
                TextButton(onClick = viewModel::load) { Text("Reintentar") }
                TextButton(onClick = onBack) { Text("Volver") }
            }
        }

        else -> {
            val charge = state.charge!!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    charge.trackingCode ?: "Cargo",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    charge.customerName ?: "—",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(charge.operation.description, style = MaterialTheme.typography.bodyMedium)

                Text("Total cargo: ${money.format(charge.operation.amount)}")
                Text("Pagado: ${money.format(charge.paidAmount)}")
                Text(
                    "Pendiente: ${money.format(charge.outstanding)}",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleSmall
                )

                if (!charge.isFullyPaid) {
                    Text("Registrar cobro", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = state.paymentAmount,
                        onValueChange = viewModel::onPaymentAmountChange,
                        label = { Text("Monto") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !state.isSaving
                    )
                    OutlinedTextField(
                        value = state.paymentDescription,
                        onValueChange = viewModel::onPaymentDescriptionChange,
                        label = { Text("Descripción") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !state.isSaving
                    )
                    OutlinedTextField(
                        value = state.documentReference,
                        onValueChange = viewModel::onDocumentReferenceChange,
                        label = { Text("Referencia documento (opcional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !state.isSaving
                    )
                    Button(
                        onClick = viewModel::submitPayment,
                        enabled = state.canPay,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.height(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Registrar cobro")
                        }
                    }
                }

                if (state.errorMessage != null) {
                    Text(state.errorMessage!!, color = MaterialTheme.colorScheme.error)
                }
                if (state.successMessage != null) {
                    Text(state.successMessage!!, color = MaterialTheme.colorScheme.primary)
                }

                Text("Cobros registrados", style = MaterialTheme.typography.titleSmall)
                if (state.payments.isEmpty()) {
                    Text(
                        "Aún no hay cobros",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.payments.forEach { payment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(payment.description)
                                Text(
                                    payment.occurredAt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(money.format(payment.amount))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }

                TextButton(onClick = onBack) { Text("Cerrar") }
            }
        }
    }
}
