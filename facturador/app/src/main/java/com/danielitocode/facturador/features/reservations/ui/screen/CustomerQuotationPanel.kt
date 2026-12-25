package com.danielitocode.facturador.features.reservations.ui.screen

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.ui.viewmodel.CustomerQuotationViewModel
import com.danielitocode.facturador.infrastructure.pdf.InvoicePdfGenerator
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxPanelSkeleton
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun CustomerQuotationPanel(
    reservation: Reservation,
    modifier: Modifier = Modifier,
    viewModel: CustomerQuotationViewModel = koinViewModel(parameters = { parametersOf(reservation.id) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val money = NumberFormat.getCurrencyInstance(Locale("es", "US"))
    val cupNumber = NumberFormat.getNumberInstance(Locale("es", "CU"))
    if (!state.isLoading && state.quotation == null &&
        state.errorMessage == "Cotización disponible únicamente para Admin o Engineer con permisos."
    ) return
    SoluxPanelCard(
        title = "Cotización preliminar para cliente",
        subtitle = "Previsión económica · No es factura ni cargo definitivo",
        icon = Icons.Filled.PictureAsPdf,
        modifier = modifier
    ) {
        if (state.isLoading) {
            SoluxPanelSkeleton(lines = 3)
            return@SoluxPanelCard
        }
        val quotation = state.quotation
        if (quotation == null) {
            Text(
                "Guarda previsión de mano de obra y consumibles antes de generar cotización.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SoluxMessageBanner(error = state.errorMessage, success = state.successMessage)
            return@SoluxPanelCard
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = state.recipient,
                onValueChange = viewModel::onRecipient,
                label = { Text("Email o destinatario") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = state.canWrite && !state.isSaving
            )
            OutlinedTextField(
                value = state.laborAmount,
                onValueChange = viewModel::onLaborAmount,
                label = { Text("Mano de obra prevista (USD)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = state.canWrite && !state.isSaving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = state.includesBreakdown,
                    onCheckedChange = viewModel::onBreakdown,
                    enabled = state.canWrite && !state.isSaving
                )
                Text("Incluir desglose de materiales y mano de obra")
            }
            if (state.includesBreakdown) {
                Text("Materiales previstos", style = MaterialTheme.typography.titleSmall)
                quotation.lines.forEachIndexed { index, line ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(line.description, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${line.quantity.stripTrailingZeros().toPlainString()} ${line.unit} · ${line.currency} · subtotal ${if (line.currency == "CUP") "CUP ${cupNumber.format(line.total)}" else money.format(line.total)}" +
                                if (line.currency == "CUP" && quotation.exchangeRate != null) " · ${money.format(line.total.divide(quotation.exchangeRate, 2, java.math.RoundingMode.HALF_UP))}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = line.unitPrice.toPlainString(),
                            onValueChange = { viewModel.onLinePrice(index, it) },
                            label = { Text("Precio unitario (${line.currency})") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            enabled = state.canWrite && !state.isSaving,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                }
            }
            Text(
                "Materiales previstos: CUP ${cupNumber.format(quotation.materialsTotalCup)} · equivalente ${money.format(quotation.materialsTotalUsd)}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Total previsto: ${money.format(quotation.total)}" + (quotation.exchangeRate?.let { " · CUP ${cupNumber.format(quotation.total.multiply(it))}" } ?: ""),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "Tasa aplicada: ${quotation.exchangeRate?.toPlainString() ?: "No disponible"} CUP/USD · ${quotation.exchangeRateAt ?: "sin fecha"} · ${quotation.exchangeRateSource ?: "sin fuente"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "La previsión no es precio final ni compromiso de cobro. Factores fijados en USD se recomiendan facturar en USD. El importe final se calculará al cerrar el trabajo con consumos reales y tasa vigente ese día.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Cantidades e importes pueden variar por demanda y consumo real, comportamiento de materiales, montaje, condiciones detectadas y exigencias técnicas del proceso.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.canWrite) SoluxSubmitButton(
                text = "Guardar / actualizar cotización",
                onClick = { viewModel.save() },
                enabled = state.canWrite && !state.isSaving,
                isLoading = state.isSaving,
                leadingIcon = Icons.Filled.PictureAsPdf
            )
            val saved = state.hasPersistedQuotation
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            if (!viewModel.isShareAllowedNow()) return@launch
                            val file: File = InvoicePdfGenerator().generateQuotation(
                            filesDir = context.filesDir,
                            reservation = reservation,
                            quotation = quotation.copy(
                                recipient = state.recipient.trim(),
                                includesBreakdown = state.includesBreakdown,
                                laborAmount = state.laborAmount.toBigDecimalOrNull() ?: quotation.laborAmount
                            ),
                            userId = state.userId
                        )
                            val channel = shareQuotation(context, file, "other")
                            viewModel.recordShare(channel)
                        }
                    },
                    enabled = saved && state.canShare,
                    modifier = Modifier.weight(1f)
                ) {
                    androidx.compose.material3.Icon(Icons.Filled.Share, contentDescription = null)
                    Text("Compartir")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "email" to "Email",
                    "whatsapp" to "WhatsApp",
                    "messenger" to "Messenger",
                    "telegram" to "Telegram"
                ).forEach { (channel, label) ->
                    androidx.compose.material3.TextButton(
                        onClick = {
                            coroutineScope.launch {
                                if (!viewModel.isShareAllowedNow()) return@launch
                                val file = InvoicePdfGenerator().generateQuotation(
                                context.filesDir,
                                reservation,
                                quotation.copy(
                                    recipient = state.recipient.trim(),
                                    includesBreakdown = state.includesBreakdown,
                                    laborAmount = state.laborAmount.toBigDecimalOrNull() ?: quotation.laborAmount
                                ),
                                state.userId
                            )
                                val deliveredChannel = shareQuotation(context, file, channel)
                                viewModel.recordShare(deliveredChannel)
                            }
                        },
                        enabled = saved && state.canShare
                    ) { Text(label) }
                }
            }
            SoluxMessageBanner(error = state.errorMessage, success = state.successMessage)
        }
    }
}

private fun shareQuotation(context: android.content.Context, file: File, channel: String): String {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val packageName = when (channel) {
        "email" -> "com.google.android.gm"
        "whatsapp" -> "com.whatsapp"
        "messenger" -> "com.facebook.orca"
        "telegram" -> "org.telegram.messenger"
        else -> null
    }
    val targeted = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = android.content.ClipData.newUri(context.contentResolver, file.name, uri)
        if (packageName != null) setPackage(packageName)
    }
    try {
        if (packageName != null && targeted.resolveActivity(context.packageManager) == null) {
            val chooser = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    clipData = targeted.clipData
                },
                "Compartir cotización"
            )
            context.startActivity(chooser)
            return "other"
        } else {
            context.startActivity(Intent.createChooser(targeted, "Compartir cotización"))
            return channel
        }
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent.createChooser(targeted, "Compartir cotización"))
        return "other"
    }
}
