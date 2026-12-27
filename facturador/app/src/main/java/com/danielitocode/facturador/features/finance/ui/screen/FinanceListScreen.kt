package com.danielitocode.facturador.features.finance.ui.screen

import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialSummary
import com.danielitocode.facturador.features.finance.ui.viewmodel.FinanceListViewModel
import com.danielitocode.facturador.ui.foundation.SoluxBackdrop
import com.danielitocode.facturador.ui.foundation.SoluxChoiceChip
import com.danielitocode.facturador.ui.foundation.SoluxEmptyState
import com.danielitocode.facturador.ui.foundation.SoluxErrorState
import com.danielitocode.facturador.ui.foundation.SoluxNavigableCard
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxSpinningRefresh
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.foundation.SoluxStatusDot
import com.danielitocode.facturador.ui.theme.SoluxTheme
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import java.text.NumberFormat
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun FinanceListRoute(
    onOpenCharge: (String) -> Unit,
    onOpenInvoices: () -> Unit,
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
        onOpenCharge = onOpenCharge,
        onOpenInvoices = onOpenInvoices
    )
}

private enum class FinanceScreenState { Loading, Error, Empty, Content }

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
    onOpenInvoices: () -> Unit,
    modifier: Modifier = Modifier
) {
    val money = remember { NumberFormat.getCurrencyInstance(Locale("es", "US")) }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val screenState = when {
        isLoading -> FinanceScreenState.Loading
        errorMessage != null && items.isEmpty() && summary == null -> FinanceScreenState.Error
        items.isEmpty() && summary == null && !summaryUnavailable -> FinanceScreenState.Empty
        else -> FinanceScreenState.Content
    }

    Box(modifier.fillMaxSize()) {
        SoluxBackdrop()

AdaptiveContent(modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        ) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Finanzas",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        AnimatedVisibility(
                            visible = screenState == FinanceScreenState.Content,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Text(
                                "Saldo pendiente ${money.format(totalOutstanding)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                actions = {
                    androidx.compose.material3.TextButton(onClick = onOpenInvoices) { Text("Facturas") }
                    SoluxSpinningRefresh(
                        spinning = isLoading,
                        onClick = onRefresh,
                        enabled = !isLoading,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                ),
                scrollBehavior = scrollBehavior,
            )

            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SoluxChoiceChip(
                    label = if (filterOutstandingOnly) "Pendientes" else "Todos",
                    selected = filterOutstandingOnly,
                    onClick = onToggleFilter,
                )
            }

            AnimatedContent(
                targetState = screenState,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 60)) +
                        scaleIn(
                            initialScale = 0.96f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessLow,
                            ),
                        )) togetherWith fadeOut(tween(120))
                },
                modifier = Modifier.fillMaxSize(),
                label = "finance-state",
            ) { target ->
                when (target) {
                    FinanceScreenState.Loading -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Cargando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    FinanceScreenState.Error -> SoluxErrorState(
                        message = errorMessage.orEmpty(),
                        onRetry = onRefresh,
                    )

                    FinanceScreenState.Empty -> SoluxEmptyState(
                        title = if (filterOutstandingOnly) {
                            "No hay cargos pendientes"
                        } else {
                            "Sin operaciones"
                        },
                        icon = Icons.Filled.Payments,
                    )

                    FinanceScreenState.Content -> FinanceContent(
                        items = items,
                        summary = summary,
                        summaryUnavailable = summaryUnavailable,
                        errorMessage = errorMessage,
                        money = money,
                        filterOutstandingOnly = filterOutstandingOnly,
                        onOpenCharge = onOpenCharge,
                    )
                }
            }
        }
}
    }
}

@Composable
private fun FinanceContent(
    items: List<CustomerCharge>,
    summary: FinancialSummary?,
    summaryUnavailable: Boolean,
    errorMessage: String?,
    money: NumberFormat,
    filterOutstandingOnly: Boolean,
    onOpenCharge: (String) -> Unit,
) {
    var introDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1000.milliseconds)
        introDone = true
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 24.dp + navBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (summary != null) {
            item(key = "summary") {
                SoluxPanelCard(
                    title = "Resumen del período",
                    icon = Icons.Filled.Payments,
                    subtitle = "Mes en curso · admin",
                ) {
                    SummaryRow("Ventas brutas", money.format(summary.salesGross))
                    SummaryRow("Cobros clientes", money.format(summary.customerCashIn))
                    SummaryRow("Flujo estimado", money.format(summary.estimatedCashFlow))
                    SummaryRow(
                        "Cargos sin cobrar",
                        money.format(summary.unpaidCustomerCharges),
                        emphasize = true,
                    )
                }
            }
        } else if (summaryUnavailable) {
            item(key = "summary_na") {
                Text(
                    "Resumen del período disponible solo para administradores.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (errorMessage != null) {
            item(key = "err") {
                Text(errorMessage, color = MaterialTheme.colorScheme.error)
            }
        }

        if (items.isEmpty()) {
            item(key = "empty_filter") {
                Text(
                    if (filterOutstandingOnly) "No hay cargos pendientes" else "Sin operaciones",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            itemsIndexed(items, key = { _, c -> c.operation.id }) { index, charge ->
                SoluxStaggered(
                    index = index.coerceAtMost(8),
                    enabled = !introDone,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ChargeListItem(
                        charge = charge,
                        money = money,
                        onClick = { onOpenCharge(charge.operation.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, emphasize: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = if (emphasize) {
                MaterialTheme.typography.titleSmall
            } else {
                MaterialTheme.typography.bodyMedium
            },
        )
        Text(
            value,
            style = if (emphasize) {
                MaterialTheme.typography.titleSmall
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = if (emphasize) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun ChargeListItem(
    charge: CustomerCharge,
    money: NumberFormat,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val statusLabel = when {
        charge.isFullyPaid -> "Pagado"
        charge.isPartiallyPaid -> "Parcial"
        else -> "Pendiente"
    }
    val statusColor = when {
        charge.isFullyPaid -> SoluxTheme.extra.leaf
        charge.isPartiallyPaid -> SoluxTheme.extra.sun
        else -> scheme.error
    }

    SoluxNavigableCard(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = CircleShape, color = scheme.primaryContainer) {
                    Text(
                        text = charge.trackingCode ?: charge.operation.id.take(8),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onPrimaryContainer,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                SoluxStatusDot(label = statusLabel, color = statusColor)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = charge.customerName ?: charge.operation.description,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Cargo ${money.format(charge.operation.amount)} · Pendiente ${money.format(charge.outstanding)}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}
