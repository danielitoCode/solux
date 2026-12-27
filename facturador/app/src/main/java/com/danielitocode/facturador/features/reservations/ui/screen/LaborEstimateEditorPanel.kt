package com.danielitocode.facturador.features.reservations.ui.screen

import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveFormLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.ui.viewmodel.LaborEstimateEditorViewModel
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxPanelSkeleton
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import com.danielitocode.facturador.ui.foundation.SoluxTextField
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun LaborEstimateEditorPanel(
    reservationId: String,
    modifier: Modifier = Modifier,
    viewModel: LaborEstimateEditorViewModel = koinViewModel(parameters = { parametersOf(reservationId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SoluxPanelCard(
        title = "Presupuesto de mano de obra",
        subtitle = "Cálculo automático según tarifas de negocio · USD",
        icon = Icons.Filled.Calculate,
        modifier = modifier
    ) {
        if (state.isLoading) {
            SoluxPanelSkeleton(lines = 3)
            return@SoluxPanelCard
        }

        AdaptiveFormLayout(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SoluxTextField(
                value = state.panelCount,
                onValueChange = viewModel::onPanelCount,
                label = "Cantidad de paneles",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            SoluxTextField(
                value = state.roofPercent,
                onValueChange = viewModel::onRoofPercent,
                label = "Recargo por techo, altura o acceso (%) · máximo 30",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            SoluxTextField(
                value = state.backupPowerKw,
                onValueChange = viewModel::onBackupPower,
                label = "Potencia de respaldo (kW, opcional)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = state.groundingRequired,
                    onCheckedChange = viewModel::onGroundingRequired
                )
                Text("Incluir puesta a tierra · 10 USD")
            }
            SoluxTextField(
                value = state.discountAmount,
                onValueChange = viewModel::onDiscountAmount,
                label = "Descuento de mano de obra (USD)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )

            state.breakdown?.let { result ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BreakdownRow("Montaje de paneles", result.panelInstallationAmount)
                    BreakdownRow("Fabricación de bases", result.baseInstallationAmount)
                    BreakdownRow("Recargo", result.roofAdjustmentAmount)
                    BreakdownRow("Instalación de respaldo", result.backupInstallationAmount)
                    BreakdownRow("Puesta a tierra", result.groundingAmount)
                    BreakdownRow("Precio original", result.originalAmount)
                    BreakdownRow("Descuento", result.discountAmount)
                    BreakdownRow("Precio final", result.finalAmount, emphasized = true)
                }
            } ?: Text(
                "Introduce valores válidos. Descuento no puede superar precio original.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )

            val breakdown = state.breakdown
            val calculatedCost = state.calculatedCost
            if (state.belowMinimumLaborPrice && calculatedCost != null && breakdown != null) {
                Text(
                    "Alerta: precio final (${breakdown.finalAmount.setScale(2).toPlainString()} USD) inferior al 80% del coste de mano de obra (${calculatedCost.setScale(2).toPlainString()} USD). Revisa el descuento. Puedes guardar igualmente.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            } else if (calculatedCost == null) {
                Text(
                    "Coste interno de mano de obra no registrado; no es posible evaluar el mínimo del 80%.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                "El descuento afecta solo a mano de obra. Este presupuesto no registra consumo ni cierra el trabajo.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            SoluxMessageBanner(error = state.errorMessage, success = state.successMessage)
            SoluxSubmitButton(
                text = "Guardar mano de obra",
                onClick = viewModel::save,
                enabled = state.breakdown != null && !state.isSaving && state.canEdit,
                isLoading = state.isSaving,
                leadingIcon = Icons.Filled.Calculate
            )
        }
        }
    }
}

@Composable
private fun BreakdownRow(label: String, amount: java.math.BigDecimal, emphasized: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = if (emphasized) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            "${amount.setScale(2).toPlainString()} USD",
            style = if (emphasized) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
