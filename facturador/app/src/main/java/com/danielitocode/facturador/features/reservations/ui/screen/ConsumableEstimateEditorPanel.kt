package com.danielitocode.facturador.features.reservations.ui.screen

import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveFormLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableForecastCalculator
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableForecastInput
import com.danielitocode.facturador.features.reservations.domain.entities.ForecastMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ForecastMaterialType
import com.danielitocode.facturador.features.reservations.domain.entities.ForecastRoofType
import com.danielitocode.facturador.features.reservations.domain.entities.highestCostSupportProduct
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.ui.viewmodel.ConsumableEstimateEditorViewModel
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxPanelSkeleton
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import com.danielitocode.facturador.ui.foundation.SoluxTextField
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ConsumableEstimateEditorPanel(
    reservationId: String,
    modifier: Modifier = Modifier,
    viewModel: ConsumableEstimateEditorViewModel = koinViewModel(parameters = { parametersOf(reservationId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val money = remember { NumberFormat.getNumberInstance(Locale("es", "CU")) }
    val usdMoney = remember { NumberFormat.getCurrencyInstance(Locale("es", "US")) }
    val forecastRoof = state.surveyRoof.takeIf { it.isNotBlank() }
        ?.let { runCatching { ForecastRoofType.valueOf(it) }.getOrNull() }
    val panelCount = state.surveyPanels.toIntOrNull()?.takeIf { it > 0 }
    val generatedMaterials = remember(panelCount) { panelCount?.let { ConsumableForecastCalculator.calculate(ConsumableForecastInput(panelCount = it)) }.orEmpty() }
    var generatedProductIds by remember(panelCount) { mutableStateOf<Map<ForecastMaterialType, String>>(emptyMap()) }

    SoluxPanelCard(
        title = "Presupuesto de consumibles",
        subtitle = "Previsión editable · no representa consumo real ni genera cargos",
        icon = Icons.Filled.Inventory2,
        modifier = modifier
    ) {
        if (state.isLoading) {
            SoluxPanelSkeleton(lines = 3)
            return@SoluxPanelCard
        }

        AdaptiveFormLayout(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Cálculo automático de materiales", style = MaterialTheme.typography.titleSmall)
            Text(
                "Cantidades calculadas desde N del presupuesto de mano de obra. No se solicita nuevamente el número de paneles.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (panelCount == null) {
                Text(
                    "Guarda primero el presupuesto de mano de obra para obtener N y calcular materiales.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                generatedMaterials.forEach { material ->
                    val label = when (material.type) {
                        ForecastMaterialType.EXPANSER -> "Expansores"
                        ForecastMaterialType.PANEL_SCREW -> "Tornillos de panel"
                        ForecastMaterialType.BASE_SCREW -> "Tornillos de bases"
                        ForecastMaterialType.SUPPORT -> "Material de soporte"
                        ForecastMaterialType.CUTTING_DISC -> "Discos de corte"
                    }
                    Text(
                        "$label: ${material.quantity.toPlainString()} ${material.unit}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (ConsumableForecastCalculator.requiresManualBaseScrews(panelCount)) {
                    Text(
                        "Tornillos de bases: cantidad no definida para N=$panelCount. No se extrapola; requiere cantidad manual confirmada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (state.canGenerateForecast) {
                Text("Generar previsión automática", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Paneles (N): " + state.surveyPanels.ifBlank { "Pendiente en presupuesto de mano de obra" }, style = MaterialTheme.typography.bodyMedium)
                    Text("N se toma del presupuesto de mano de obra. Bases y materiales se calculan desde ese mismo valor.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                CatalogProductPicker(
                    selectedLabel = when (forecastRoof) {
                        ForecastRoofType.CONCRETE -> "Techo de concreto"
                        ForecastRoofType.ZINC -> "Techo de zinc"
                        ForecastRoofType.FIBERCEMENT -> "Techo de fibrocemento"
                        ForecastRoofType.OTHER -> "Otro techo"
                        null -> "Seleccionar tipo de techo"
                    },
                    options = listOf(ForecastRoofType.CONCRETE.name to "Techo de concreto", ForecastRoofType.ZINC.name to "Techo de zinc", ForecastRoofType.FIBERCEMENT.name to "Techo de fibrocemento", ForecastRoofType.OTHER.name to "Otro techo"),
                    enabled = !state.isSaving,
                    onSelect = viewModel::onSurveyRoof
                )
                CatalogProductPicker(
                    selectedLabel = when (state.surveyWelding) {
                        true -> "Soldadura: sí"
                        false -> "Soldadura: no"
                        null -> "¿Requiere soldadura?"
                    },
                    options = listOf("yes" to "Sí, requiere soldadura", "no" to "No requiere soldadura"),
                    enabled = !state.isSaving,
                    onSelect = { viewModel.onSurveyWelding(it == "yes") }
                )
                if (forecastRoof == ForecastRoofType.ZINC) {
                    CatalogProductPicker(
                        selectedLabel = when (state.surveyBeam) {
                            true -> "Viga de apoyo: sí"
                            false -> "Viga de apoyo: no"
                            null -> "¿Existe viga de apoyo?"
                        },
                        options = listOf("yes" to "Sí, existe viga", "no" to "No existe viga"),
                        enabled = !state.isSaving,
                        onSelect = { viewModel.onSurveyBeam(it == "yes") }
                    )
                }
                SoluxSubmitButton(
                    text = "Guardar levantamiento técnico",
                    onClick = viewModel::saveSurvey,
                    enabled = panelCount != null && state.canSaveSurvey && state.surveyDirty && !state.isSurveySaving,
                    isLoading = state.isSurveySaving,
                    leadingIcon = Icons.Filled.Save
                )
                Text(
                    if (panelCount == null) "Primero guarda el presupuesto de mano de obra con N. Después completa y guarda levantamiento técnico."
                    else "Materiales calculados automáticamente desde N. Guarda el levantamiento para habilitar persistencia de previsión.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                generatedMaterials.forEach { material ->
                    ForecastMaterialSuggestionRow(
                        material = material,
                        products = state.products,
                        money = money,
                        selectedProductId = generatedProductIds[material.type],
                        enabled = !state.isSaving,
                        onSelect = { productId ->
                            generatedProductIds = generatedProductIds + (material.type to productId)
                        }
                    )
                }
                if (generatedMaterials.isNotEmpty()) {
                    val completeSelection = generatedMaterials.all { material ->
                        val selectedId = generatedProductIds[material.type]
                            ?: if (material.type == ForecastMaterialType.SUPPORT) highestCostSupportProduct(state.products)?.id else null
                        selectedId != null
                    }
                    Text("Cada línea requiere producto de catálogo. La previsión usa el mayor precio reportado disponible; sin reportes, usa coste base. Soporte selecciona mayor referencia entre materiales de soporte.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SoluxSubmitButton(
                        text = "Guardar previsión completa",
                        onClick = {
                            val selected = generatedMaterials.mapNotNull { material ->
                                val productId = generatedProductIds[material.type]
                                    ?: if (material.type == ForecastMaterialType.SUPPORT) highestCostSupportProduct(state.products)?.id else null
                                productId?.let { material to it }
                            }
                            if (selected.size == generatedMaterials.size) viewModel.replaceGeneratedForecast(selected)
                        },
                        enabled = !state.isSaving && !state.surveyDirty && completeSelection,
                        isLoading = state.isSaving
                    )
                }
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            Text(
                text = "Consumibles previstos · CUP",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            CatalogProductPicker(
                selectedLabel = state.products.firstOrNull { it.id == state.selectedProductId }
                    ?.let { "${it.name} · ${it.unit}" },
                options = state.products.map { it.id to "${it.name} · ${it.unit}" },
                enabled = state.canEdit && !state.isSaving,
                onSelect = viewModel::onProductSelected
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoluxTextField(
                    value = state.quantity,
                    onValueChange = viewModel::onQuantityChange,
                    label = "Cantidad",
                    modifier = Modifier.weight(1f),
                    enabled = state.canEdit && !state.isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (state.canEditPrices) {
                    SoluxTextField(
                        value = state.estimatedUnitCost,
                        onValueChange = viewModel::onUnitCostChange,
                        label = "Costo unitario estimado (CUP)",
                        modifier = Modifier.weight(1f),
                        enabled = !state.isSaving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            }
            if (state.canEditPrices) {
                SoluxTextField(
                    value = state.notes,
                    onValueChange = viewModel::onNotesChange,
                    label = "Nota del presupuesto (opcional)",
                    enabled = !state.isSaving
                )
            } else {
                Text(
                    text = "Previsión inicial editable por Ingeniero responsable mientras el trabajo esté pending o confirmed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoluxSubmitButton(
                    text = if (state.editingEstimateId == null) "Agregar previsión" else "Guardar cambios",
                    onClick = viewModel::saveEstimate,
                    enabled = state.canEdit && !state.isSaving &&
                        state.quantity.isNotBlank() &&
                        (state.selectedProductId.isNotBlank() || state.editingEstimateId != null),
                    isLoading = state.isSaving,
                    leadingIcon = Icons.Filled.Save,
                    modifier = Modifier.weight(1f)
                )
                if (state.editingEstimateId != null) {
                    SoluxSubmitButton(
                        text = "Cancelar",
                        onClick = viewModel::cancelEstimateEdit,
                        enabled = !state.isSaving
                    )
                }
            }

            if (state.estimates.isEmpty()) {
                Text(
                    text = "Sin consumibles previstos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.estimates.forEach { estimate ->
                        ConsumableEstimateRow(
                            estimate = estimate,
                            money = money,
                            enabled = state.canEdit && !state.isSaving,
                            onEdit = { viewModel.editEstimate(estimate.id) },
                            onRemove = { viewModel.removeEstimate(estimate.id) }
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EstimateTotalRow(
                    label = "Mano de obra",
                    amount = usdMoney.format(state.laborFinalAmount)
                )
                EstimateTotalRow(
                    label = "Consumibles previstos",
                    amount = "CUP ${money.format(state.estimatedTotal)}"
                )
                EstimateTotalRow(
                    label = "Presupuesto estimado combinado",
                    amount = state.usdCupRate?.let { rate ->
                        "USD ${usdMoney.format(state.laborFinalAmount.add(state.estimatedTotal.divide(rate, 2, java.math.RoundingMode.HALF_UP)))} · CUP ${money.format(state.laborFinalAmount.multiply(rate).add(state.estimatedTotal))}"
                    } ?: "Tasa USD/CUP no disponible"
                )
            }

            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "Material aportado por cliente",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            LinkedEstimatePicker(
                selectedLabel = state.estimates.firstOrNull { it.id == state.linkedEstimateId }
                    ?.description ?: "Sin vincular a previsión",
                estimates = state.estimates,
                enabled = state.canEdit && !state.isSaving,
                onSelect = viewModel::onLinkedEstimateSelected
            )
            SoluxTextField(
                value = state.customerDescription,
                onValueChange = viewModel::onCustomerDescriptionChange,
                label = "Descripción",
                enabled = state.canEdit && !state.isSaving
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoluxTextField(
                    value = state.customerQuantity,
                    onValueChange = viewModel::onCustomerQuantityChange,
                    label = "Cantidad",
                    modifier = Modifier.weight(1f),
                    enabled = state.canEdit && !state.isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                SoluxTextField(
                    value = state.customerUnit,
                    onValueChange = viewModel::onCustomerUnitChange,
                    label = "Unidad",
                    modifier = Modifier.weight(1f),
                    enabled = state.canEdit && !state.isSaving
                )
            }
            SoluxTextField(
                value = state.customerNotes,
                onValueChange = viewModel::onCustomerNotesChange,
                label = "Nota (opcional)",
                enabled = state.canEdit && !state.isSaving
            )
            SoluxSubmitButton(
                text = "Registrar aporte del cliente",
                onClick = viewModel::saveCustomerMaterial,
                enabled = state.canEdit && !state.isSaving &&
                    state.customerDescription.isNotBlank() &&
                    state.customerQuantity.isNotBlank() &&
                    state.customerUnit.isNotBlank(),
                isLoading = state.isSaving,
                leadingIcon = Icons.Filled.Save
            )

            if (state.customerMaterials.isEmpty()) {
                Text(
                    text = "Sin materiales aportados por cliente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.customerMaterials.forEach { material ->
                        CustomerMaterialRow(
                            material = material,
                            enabled = state.canEdit && !state.isSaving,
                            onRemove = { viewModel.removeCustomerMaterial(material.id) }
                        )
                    }
                }
            }

            Text(
                text = "Aportes del cliente no generan coste Solux. Eliminar una previsión no elimina el aporte vinculado. El cierre y factura final usan consumos reales confirmados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SoluxMessageBanner(error = state.errorMessage, success = state.successMessage)
        }
        }
    }
}

@Composable
private fun CatalogProductPicker(
    selectedLabel: String?,
    options: List<Pair<String, String>>,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        onClick = { if (enabled) expanded = true },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 15.dp)) {
            Text(
                text = selectedLabel ?: "Seleccionar consumible del catálogo",
                style = MaterialTheme.typography.bodyLarge,
                color = if (selectedLabel == null) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (options.isEmpty()) {
                    DropdownMenuItem(text = { Text("Catálogo sin elementos") }, onClick = { expanded = false })
                } else {
                    options.forEach { (id, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onSelect(id)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastMaterialSuggestionRow(
    material: ForecastMaterial,
    products: List<com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct>,
    money: NumberFormat,
    selectedProductId: String?,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    val defaultProduct = if (material.type == ForecastMaterialType.SUPPORT) highestCostSupportProduct(products) else null
    val options = if (material.type == ForecastMaterialType.SUPPORT && defaultProduct != null) {
        listOf(defaultProduct)
    } else {
        products
    }
    val selected = options.firstOrNull { it.id == (selectedProductId ?: defaultProduct?.id) }
    val label = when (material.type) {
        ForecastMaterialType.EXPANSER -> "Expansores"
        ForecastMaterialType.PANEL_SCREW -> "Tornillos de panel"
        ForecastMaterialType.BASE_SCREW -> "Tornillos de bases"
        ForecastMaterialType.SUPPORT -> "Material de soporte"
        ForecastMaterialType.CUTTING_DISC -> "Discos de corte"
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${label}: ${material.quantity.toPlainString()} ${material.unit}", style = MaterialTheme.typography.bodyMedium)
        CatalogProductPicker(
            selectedLabel = selected?.let { "${it.name} · Máximo reportado CUP ${money.format(it.forecastReferencePrice)}/${it.unit}" },
            options = options.map { it.id to "${it.name} · ${it.unit}" },
            enabled = enabled,
            onSelect = onSelect
        )
    }
}

@Composable
private fun LinkedEstimatePicker(
    selectedLabel: String,
    estimates: List<ConsumableEstimate>,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { if (enabled) expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(
                text = selectedLabel,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 15.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Sin vincular a previsión") },
                onClick = {
                    onSelect("")
                    expanded = false
                }
            )
            estimates.forEach { estimate ->
                DropdownMenuItem(
                    text = { Text(estimate.description) },
                    onClick = {
                        onSelect(estimate.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ConsumableEstimateRow(
    estimate: ConsumableEstimate,
    money: NumberFormat,
    enabled: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(estimate.description, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "${estimate.quantity.toPlainString()} ${estimate.unit} × CUP ${money.format(estimate.estimatedUnitCost)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Estimado: CUP ${money.format(estimate.estimatedTotalCost)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (estimate.notes.isNotBlank()) {
                    Text(estimate.notes, style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(onClick = onEdit, enabled = enabled) {
                Icon(Icons.Filled.Edit, contentDescription = "Editar previsión")
            }
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "Eliminar previsión",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun CustomerMaterialRow(
    material: CustomerProvidedMaterial,
    enabled: Boolean,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(material.description, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Cliente aporta: ${material.quantity.toPlainString()} ${material.unit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (material.notes.isNotBlank()) Text(material.notes, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Eliminar aporte", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun EstimateTotalRow(label: String, amount: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(amount, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}
