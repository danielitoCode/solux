package com.danielitocode.facturador.features.reservations.ui.screen

import android.content.ClipData
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.reservations.ui.model.CloseoutUiState
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobCloseoutViewModel
import com.danielitocode.facturador.infrastructure.pdf.InvoicePdfGenerator
import com.danielitocode.facturador.infrastructure.pdf.InvoiceBrandingProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import java.io.File
import java.text.NumberFormat
import java.util.Locale

@Composable
fun JobCloseoutPanel(
    reservationId: String,
    status: ReservationStatus,
    onClosed: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JobCloseoutViewModel = koinViewModel(
        parameters = { parametersOf(reservationId, status, onClosed) }
    )
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var generatingInvoice by remember { mutableStateOf(false) }
    var invoiceError by remember { mutableStateOf<String?>(null) }
    val generator = remember { InvoicePdfGenerator() }
    val getSessionUser: GetSessionUserUseCase = koinInject()
    var invoiceUserId by remember { mutableStateOf<String?>(null) }
    val brandingProvider = remember(context) { InvoiceBrandingProvider(context) }
    val savedInvoice = remember(reservationId, state.closeout?.id, state.status, invoiceUserId) {
        invoiceUserId?.let { generator.existingFile(context.filesDir, reservationId, it) }
    }

    LaunchedEffect(status) {
        viewModel.updateStatus(status)
    }

    CloseoutPanelContent(
        state = state,
        onLaborChargeChange = viewModel::onLaborChargeChange,
        onOtherChargeChange = viewModel::onOtherChargeChange,
        onNotesChange = viewModel::onNotesChange,
        onMaterialsConfirmedChange = viewModel::onMaterialsConfirmedChange,
        onClose = viewModel::submitClose,
        onRefresh = viewModel::load,
        onGenerateInvoice = {
            invoiceError = null
            scope.launch {
                generatingInvoice = true
                try {
                    val userId = getSessionUser().getOrThrow()?.id ?: error("Sesión no disponible")
                    invoiceUserId = userId
                    val file = withContext(Dispatchers.IO) {
                        if (state.canGenerateInvoice) {
                            val branding = brandingProvider.load()
                            generator.generate(
                                context.filesDir,
                                requireNotNull(state.reservation),
                                requireNotNull(state.preview),
                                userId,
                                branding
                            )
                        } else {
                            savedInvoice?.takeIf(File::exists)
                                ?: error("Factura no disponible sin conexión. Genérela cuando el cierre esté sincronizado.")
                        }
                    }
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Compartir factura final"))
                } catch (error: Exception) {
                    invoiceError = error.message ?: "No se pudo generar la factura PDF."
                } finally {
                    generatingInvoice = false
                }
            }
        },
        generatingInvoice = generatingInvoice,
        invoiceError = invoiceError,
        hasSavedInvoice = savedInvoice?.exists() == true,
        modifier = modifier
    )
}

@Composable
private fun CloseoutPanelContent(
    state: CloseoutUiState,
    onLaborChargeChange: (String) -> Unit,
    onOtherChargeChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onMaterialsConfirmedChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    onGenerateInvoice: () -> Unit,
    generatingInvoice: Boolean,
    invoiceError: String?,
    hasSavedInvoice: Boolean,
    modifier: Modifier = Modifier
) {
    val money = remember { NumberFormat.getCurrencyInstance(Locale("es", "US")) }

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
                    Text(
                        if (state.isClosed) "Resumen del trabajo cerrado" else "Cierre financiero",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Cargo de cliente ≠ cobro. El cobro se registra en Finanzas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onRefresh, enabled = !state.isLoading && !state.isSaving) {
                    Text("Actualizar")
                }
            }

            when {
                state.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                }

                state.isClosed && state.closeout != null -> {
                    val c = state.closeout!!
                    MaterialConsumptionSummary(state = state, money = money)
                    c.materialsConfirmedAt?.let { confirmedAt ->
                        Text(
                            "Consumo confirmado por ${c.materialsConfirmedBy ?: "usuario"} · $confirmedAt",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TotalsGrid(
                        items = listOf<Pair<String, String>>(
                            "Costo materiales" to "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(c.materialCost)}",
                            "Venta materiales" to "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(c.materialsCharge)} · ${c.exchangeRate?.let { money.format(c.materialsChargeUsd) } ?: "equivalencia histórica no disponible"}",
                            "Costo mano de obra" to money.format(c.laborCost),
                            "Cargo final (USD)" to money.format(c.totalCharge),
                            "Margen estimado (USD)" to money.format(c.estimatedMargin)
                        )
                    )
                    Text(
                        "Cerrado ${c.closedAt}. Cargo pendiente de cobro desde Finanzas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (c.materialsConfirmedAt != null || hasSavedInvoice) {
                        Button(
                            onClick = onGenerateInvoice,
                            enabled = !generatingInvoice && (state.canGenerateInvoice || hasSavedInvoice),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (generatingInvoice) {
                                CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(if (state.canGenerateInvoice) "Generar y compartir factura PDF" else "Compartir factura guardada")
                            }
                        }
                    }
                }

                state.status == ReservationStatus.COMPLETED && hasSavedInvoice -> {
                    Text(
                        "Cierre sincronizado anteriormente. Factura PDF guardada en este dispositivo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onGenerateInvoice,
                        enabled = !generatingInvoice,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (generatingInvoice) "Preparando factura…" else "Compartir factura guardada")
                    }
                }

                state.canClose -> {
                    MaterialConsumptionSummary(state = state, money = money)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = state.materialsConfirmed,
                            onCheckedChange = onMaterialsConfirmedChange,
                            enabled = !state.isSaving
                        )
                        Text(
                            "Confirmo que cantidades mostradas corresponden al consumo real y que aportes del cliente están identificados.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        "Cierre atómico: registra cargo en USD, conserva consumos en CUP y fija tasa vigente del cierre.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TotalsGrid(
                        items = listOf<Pair<String, String>>(
                            "Costo materiales" to "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(state.materialCost)}",
                            "Cargo materiales" to "CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(state.materialsCharge)}",
                            "Equivalente materiales" to (state.currentExchangeRate?.let { money.format(state.materialsCharge / it) } ?: "Tasa no disponible"),
                            "Costo MO acordada" to money.format(state.laborCost),
                            "Cargo total previsto (USD)" to money.format(state.totalCharge),
                            "Margen previsto (USD)" to money.format(state.margin)
                        )
                    )
                    OutlinedTextField(
                        value = state.laborCharge,
                        onValueChange = onLaborChargeChange,
                        label = { Text("Mano de obra facturada (USD)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !state.isSaving
                    )
                    OutlinedTextField(
                        value = state.otherCharge,
                        onValueChange = onOtherChargeChange,
                        label = { Text("Cargos adicionales (USD)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !state.isSaving
                    )
                    OutlinedTextField(
                        value = state.notes,
                        onValueChange = onNotesChange,
                        label = { Text("Descripción del cargo / notas") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        enabled = !state.isSaving
                    )
                    Button(
                        onClick = onClose,
                        enabled = state.canSubmitClose,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.height(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Cerrar trabajo y registrar cargo")
                        }
                    }
                }

                else -> {
                    Text(
                        "Este trabajo no está en curso. Solo se puede cerrar desde estado En curso.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            invoiceError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.errorMessage != null) {
                Text(state.errorMessage, color = MaterialTheme.colorScheme.error)
            }
            if (state.successMessage != null) {
                Text(state.successMessage, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun MaterialConsumptionSummary(
    state: CloseoutUiState,
    money: NumberFormat
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val displayRate = state.closeout?.exchangeRate ?: state.currentExchangeRate
        val displayRateAt = state.closeout?.exchangeRateAt ?: state.currentExchangeRateAt
        Text("Consumo real de Solux", style = MaterialTheme.typography.titleSmall)
        if (state.preview?.materials.isNullOrEmpty()) {
            Text(
                "Sin consumibles de Solux registrados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            state.preview!!.materials.forEach { line ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(line.productName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${line.quantity} ${line.unit} × CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(line.unitCost)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("CUP ${NumberFormat.getNumberInstance(Locale("es", "CU")).format(line.lineTotal)}", style = MaterialTheme.typography.labelLarge)
                        displayRate?.let { rate -> Text(money.format(line.lineTotal / rate), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }

        displayRate?.let { rate ->
            Text("Tasa aplicada: $rate CUP/USD · ${displayRateAt ?: "sin fecha"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("Material aportado por cliente (sin coste Solux)", style = MaterialTheme.typography.titleSmall)
        if (state.preview?.customerMaterials.isNullOrEmpty()) {
            Text(
                "Sin aportes de cliente registrados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            state.preview!!.customerMaterials.forEach { material ->
                Text(
                    "${material.description}: ${material.quantity.toPlainString()} ${material.unit}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun TotalsGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { (label, value) ->
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(value, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                if (row.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
