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
import com.danielitocode.facturador.features.finance.domain.entities.FinancialSummary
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
        summary = state.summary,
        summaryUnavailable = state.summaryUnavailable,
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
    summary: FinancialSummary?,
    summaryUnavailable: Boolean,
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

            errorMessage != null && items.isEmpty() && summary == null -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRefresh) { Text("Reintentar") }
                }
            }

            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (summary != null) {
                    item(key = "summary") {
                        FinancialSummaryCard(summary = summary, money = money)
                    }
                } else if (summaryUnavailable) {
                    item(key = "summary_na") {
                        Text(
                            "Resumen del período disponible solo para administradores.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (errorMessage != null) {
                    item(key = "err") {
                        Text(errorMessage, color = MaterialTheme.colorScheme.error)
                    }
                }

                if (items.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            if (filterOutstandingOnly) "No hay cargos pendientes" else "Sin operaciones",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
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
}

@Composable
private fun FinancialSummaryCard(
    summary: FinancialSummary,
    money: NumberFormat
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Resumen del período (mes)", style = MaterialTheme.typography.titleMedium)
            Text(
                "RPC get_financial_summary · solo admin",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SummaryRow("Ventas brutas", money.format(summary.salesGross))
            SummaryRow("Comisión venta gestionada", money.format(summary.managedSalesCommission))
            SummaryRow("Cobros de clientes", money.format(summary.customerCashIn))
            SummaryRow("Reembolsos", money.format(summary.customerRefunds))
            SummaryRow("Gastos operativos", money.format(summary.operatingExpenses))
            SummaryRow("Compras inventario", money.format(summary.inventoryPurchases))
            SummaryRow("MO devengada", money.format(summary.laborAccrued))
            SummaryRow("Pagos a empleados", money.format(summary.employeeCashOut))
            SummaryRow("Flujo de caja estimado", money.format(summary.estimatedCashFlow))
            SummaryRow(
                "Cargos sin cobrar",
                money.format(summary.unpaidCustomerCharges),
                emphasize = true
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, emphasize: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = if (emphasize) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium
        )
        Text(
            value,
            style = if (emphasize) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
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
