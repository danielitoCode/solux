package com.danielitocode.facturador.features.reservations.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.ui.model.MaterialsUiState
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobMaterialsViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.text.NumberFormat
import java.util.Locale

@Composable
fun JobMaterialsPanel(
    reservationId: String,
    modifier: Modifier = Modifier,
    viewModel: JobMaterialsViewModel = koinViewModel(parameters = { parametersOf(reservationId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MaterialsPanelContent(
        state = state,
        onProductSelected = viewModel::onProductSelected,
        onQuantityChange = viewModel::onQuantityChange,
        onUnitCostChange = viewModel::onUnitCostChange,
        onAdjustmentTypeChange = viewModel::onAdjustmentTypeChange,
        onAdjustmentPercentChange = viewModel::onAdjustmentPercentChange,
        onNotesChange = viewModel::onNotesChange,
        onAdd = viewModel::submitAdd,
        onRemove = viewModel::remove,
        onRefresh = viewModel::load,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialsPanelContent(
    state: MaterialsUiState,
    onProductSelected: (String) -> Unit,
    onQuantityChange: (String) -> Unit,
    onUnitCostChange: (String) -> Unit,
    onAdjustmentTypeChange: (AdjustmentType) -> Unit,
    onAdjustmentPercentChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val money = remember {
        NumberFormat.getCurrencyInstance(Locale("es", "US"))
    }
    var productMenuExpanded by remember { mutableStateOf(false) }
    val selectedProduct = state.products.find { it.id == state.selectedProductId }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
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
                Column {
                    Text("Materiales consumibles", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Discos, electrodos, tornillos, canaletas…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onRefresh, enabled = !state.isLoading && !state.isSaving) {
                    Text("Actualizar")
                }
            }

            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                return@Column
            }

            ExposedDropdownMenuBox(
                expanded = productMenuExpanded,
                onExpandedChange = { productMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedProduct?.let { "${it.name} · ${it.unit}" } ?: "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Consumible del catálogo") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = productMenuExpanded,
                    onDismissRequest = { productMenuExpanded = false }
                ) {
                    if (state.products.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Catálogo vacío") },
                            onClick = { productMenuExpanded = false }
                        )
                    } else {
                        state.products.forEach { product ->
                            DropdownMenuItem(
                                text = { Text("${product.name} · ${product.unit}") },
                                onClick = {
                                    onProductSelected(product.id)
                                    productMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.quantity,
                    onValueChange = onQuantityChange,
                    label = { Text("Cantidad") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = state.unitCost,
                    onValueChange = onUnitCostChange,
                    label = { Text("Costo unit.") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdjustmentType.entries.forEach { type ->
                    FilterChip(
                        selected = state.adjustmentType == type,
                        onClick = { onAdjustmentTypeChange(type) },
                        label = {
                            Text(
                                when (type) {
                                    AdjustmentType.NONE -> "Sin ajuste"
                                    AdjustmentType.MARKUP -> "Sobrecargo"
                                    AdjustmentType.DISCOUNT -> "Descuento"
                                }
                            )
                        }
                    )
                }
            }

            if (state.adjustmentType != AdjustmentType.NONE) {
                OutlinedTextField(
                    value = state.adjustmentPercent,
                    onValueChange = onAdjustmentPercentChange,
                    label = { Text("Porcentaje") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }

            OutlinedTextField(
                value = state.notes,
                onValueChange = onNotesChange,
                label = { Text("Nota (opcional)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Button(
                onClick = onAdd,
                enabled = state.canAdd,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Agregar material al trabajo")
                }
            }

            if (state.errorMessage != null) {
                Text(state.errorMessage, color = MaterialTheme.colorScheme.error)
            }

            if (state.materials.isEmpty()) {
                Text(
                    "Todavía no hay materiales registrados en este trabajo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                state.materials.forEach { line ->
                    MaterialLineRow(
                        line = line,
                        money = money,
                        onRemove = { onRemove(line.id) },
                        enabled = !state.isSaving
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Total materiales", style = MaterialTheme.typography.titleSmall)
                    Text(
                        money.format(state.total),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun MaterialLineRow(
    line: ReservationMaterialLine,
    money: NumberFormat,
    onRemove: () -> Unit,
    enabled: Boolean
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(line.productName, style = MaterialTheme.typography.bodyLarge)
                    if (line.notes.isNotBlank()) {
                        Text(
                            line.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "${line.quantity} ${line.unit} · ${money.format(line.unitCost)} · " +
                            when (line.adjustmentType) {
                                AdjustmentType.NONE -> "sin ajuste"
                                AdjustmentType.MARKUP -> "+${line.adjustmentPercent}%"
                                AdjustmentType.DISCOUNT -> "−${line.adjustmentPercent}%"
                            },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(money.format(line.lineTotal), style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = onRemove, enabled = enabled) {
                        Text("Eliminar")
                    }
                }
            }
        }
    }
}
