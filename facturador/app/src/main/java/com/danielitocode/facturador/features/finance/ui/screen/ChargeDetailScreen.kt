package com.danielitocode.facturador.features.finance.ui.screen

import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveFormLayout
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.ui.viewmodel.ChargeDetailViewModel
import com.danielitocode.facturador.ui.foundation.SoluxBackdrop
import com.danielitocode.facturador.ui.foundation.SoluxEmptyState
import com.danielitocode.facturador.ui.foundation.SoluxErrorState
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import com.danielitocode.facturador.ui.foundation.SoluxTextField
import com.danielitocode.facturador.ui.theme.SoluxTheme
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

    ChargeDetailScreen(
        isLoading = state.isLoading,
        isSaving = state.isSaving,
        charge = state.charge,
        payments = state.payments,
        paymentAmount = state.paymentAmount,
        paymentDescription = state.paymentDescription,
        documentReference = state.documentReference,
        canPay = state.canPay,
        errorMessage = state.errorMessage,
        successMessage = state.successMessage,
        money = money,
        onPaymentAmountChange = viewModel::onPaymentAmountChange,
        onPaymentDescriptionChange = viewModel::onPaymentDescriptionChange,
        onDocumentReferenceChange = viewModel::onDocumentReferenceChange,
        onSubmitPayment = viewModel::submitPayment,
        onRetry = viewModel::load,
        onBack = onBack,
    )
}

private enum class ChargeDetailState { Loading, NotFound, Content }

@Composable
fun ChargeDetailScreen(
    isLoading: Boolean,
    isSaving: Boolean,
    charge: CustomerCharge?,
    payments: List<FinancialOperation>,
    paymentAmount: String,
    paymentDescription: String,
    documentReference: String,
    canPay: Boolean,
    errorMessage: String?,
    successMessage: String?,
    money: NumberFormat,
    onPaymentAmountChange: (String) -> Unit,
    onPaymentDescriptionChange: (String) -> Unit,
    onDocumentReferenceChange: (String) -> Unit,
    onSubmitPayment: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screenState = when {
        isLoading -> ChargeDetailState.Loading
        charge == null -> ChargeDetailState.NotFound
        else -> ChargeDetailState.Content
    }

    Box(modifier.fillMaxSize()) {
        SoluxBackdrop()

        AnimatedContent(
            targetState = screenState,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 60)) +
                    scaleIn(
                        initialScale = 0.97f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessLow,
                        ),
                    )) togetherWith fadeOut(tween(120))
            },
            modifier = Modifier.fillMaxSize(),
            label = "charge-detail-state",
        ) { target ->
            when (target) {
                ChargeDetailState.Loading -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Cargando cargo…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                ChargeDetailState.NotFound -> Column(Modifier.fillMaxSize()) {
                    DetailTopBar(title = "Cargo", onBack = onBack)
                    SoluxErrorState(
                        message = errorMessage ?: "Cargo no encontrado",
                        onRetry = onRetry,
                    )
                }

                ChargeDetailState.Content -> if (charge != null) {
                    ChargeDetailContent(
                        charge = charge,
                        payments = payments,
                        isSaving = isSaving,
                        paymentAmount = paymentAmount,
                        paymentDescription = paymentDescription,
                        documentReference = documentReference,
                        canPay = canPay,
                        errorMessage = errorMessage,
                        successMessage = successMessage,
                        money = money,
                        onPaymentAmountChange = onPaymentAmountChange,
                        onPaymentDescriptionChange = onPaymentDescriptionChange,
                        onDocumentReferenceChange = onDocumentReferenceChange,
                        onSubmitPayment = onSubmitPayment,
                        onBack = onBack,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTopBar(title: String, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            ),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChargeDetailContent(
    charge: CustomerCharge,
    payments: List<FinancialOperation>,
    isSaving: Boolean,
    paymentAmount: String,
    paymentDescription: String,
    documentReference: String,
    canPay: Boolean,
    errorMessage: String?,
    successMessage: String?,
    money: NumberFormat,
    onPaymentAmountChange: (String) -> Unit,
    onPaymentDescriptionChange: (String) -> Unit,
    onDocumentReferenceChange: (String) -> Unit,
    onSubmitPayment: () -> Unit,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

AdaptiveFormLayout(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SoluxStaggered(index = 0) {
            DetailTopBar(title = "Detalle del cargo", onBack = onBack)
        }

        SoluxStaggered(index = 1) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = scheme.surfaceContainer,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(SoluxTheme.extra.brandGradient),
                    )
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            text = charge.trackingCode ?: "Cargo",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = charge.customerName ?: "—",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = charge.operation.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        MoneyRow("Total cargo", money.format(charge.operation.amount))
                        MoneyRow("Pagado", money.format(charge.paidAmount))
                        MoneyRow(
                            "Pendiente",
                            money.format(charge.outstanding),
                            emphasize = true,
                        )
                    }
                }
            }
        }

        if (!charge.isFullyPaid) {
            SoluxStaggered(index = 2) {
                SoluxPanelCard(
                    title = "Registrar cobro",
                    icon = Icons.Filled.Payments,
                    subtitle = "Se sincroniza al tener red si estás offline",
                ) {
                    SoluxTextField(
                        value = paymentAmount,
                        onValueChange = onPaymentAmountChange,
                        label = "Monto",
                        enabled = !isSaving,
                    )
                    SoluxTextField(
                        value = paymentDescription,
                        onValueChange = onPaymentDescriptionChange,
                        label = "Descripción",
                        enabled = !isSaving,
                    )
                    SoluxTextField(
                        value = documentReference,
                        onValueChange = onDocumentReferenceChange,
                        label = "Referencia documento (opcional)",
                        enabled = !isSaving,
                    )
                    SoluxMessageBanner(error = errorMessage, success = successMessage)
                    SoluxSubmitButton(
                        text = "Registrar cobro",
                        onClick = onSubmitPayment,
                        enabled = canPay,
                        isLoading = isSaving,
                        leadingIcon = Icons.Filled.ReceiptLong,
                    )
                }
            }
        } else {
            SoluxStaggered(index = 2) {
                SoluxMessageBanner(error = errorMessage, success = successMessage)
            }
        }

        SoluxStaggered(index = 3) {
            SoluxPanelCard(
                title = "Cobros registrados",
                icon = Icons.Filled.History,
                subtitle = if (payments.isEmpty()) "Aún no hay cobros" else "${payments.size} movimiento(s)",
            ) {
                if (payments.isEmpty()) {
                    Text(
                        "Sin pagos todavía",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    payments.forEach { payment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(payment.description)
                                Text(
                                    payment.occurredAt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                money.format(payment.amount),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun MoneyRow(label: String, value: String, emphasize: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = if (emphasize) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
        )
        Text(
            value,
            style = if (emphasize) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
