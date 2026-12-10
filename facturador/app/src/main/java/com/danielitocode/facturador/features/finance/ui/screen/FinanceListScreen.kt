package com.danielitocode.facturador.features.finance.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.ui.viewmodel.FinanceListViewModel
import org.koin.androidx.compose.koinViewModel
import java.text.NumberFormat
import java.util.Locale

@Composable
fun FinanceListRoute(
    onOpenCharge: (String) -> Unit,
    viewModel: FinanceListViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    FinanceListScreen(
        isLoading = state.isLoading,
        items = state.visibleCharges,
        totalOutstanding = state.totalOutstanding,
        filterOutstandingOnly = state.filterOutstandingOnly,
        errorMessage = state.errorMessage,
        onRefresh = viewModel::refresh,
        onToggleFilter = viewModel::toggleOutstandingFilter,
        onOpenCharge = onOpenCharge
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceListScreen(
    isLoading: Boolean,
    items: List<CustomerCharge>,
    totalOutstanding: Double,
    filterOutstandingOnly: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onToggleFilter: () -> Unit,
    onOpenCharge: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val money = remember { NumberFormat.getCurrencyInstance(Locale("es", "US")) }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Finanzas") },
            actions = {
                IconButton(onClick = onRefresh, enabled = !isLoading) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Actualizar")
                }
            }
        )

        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = filterOutstandingOnly,
                onClick = onToggleFilter,
                label = { Text(if (filterOutstandingOnly) "Pendientes" else "Todos") }
            )
            Text(
                "Saldo pendiente: ${money.format(totalOutstanding)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            errorMessage != null && items.isEmpty() -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRefresh) { Text("Reintentar") }
                }
            }

            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (filterOutstandingOnly) "No hay cargos pendientes" else "Sin operaciones",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.operation.id }) { charge ->
                    ChargeListItem(
                        charge = charge,
                        money = money,
                        onClick = { onOpenCharge(charge.operation.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChargeListItem(
    charge: CustomerCharge,
    money: NumberFormat,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(Modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    charge.trackingCode ?: charge.operation.id.take(8),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    when {
                        charge.isFullyPaid -> "Pagado"
                        charge.isPartiallyPaid -> "Parcial"
                        else -> "Pendiente"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                charge.customerName ?: charge.operation.description,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                "Cargo ${money.format(charge.operation.amount)} · Pendiente ${money.format(charge.outstanding)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
