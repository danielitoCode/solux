package com.danielitocode.facturador.features.reservations.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.ui.model.MaterialsUiState
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobMaterialsViewModel
import com.danielitocode.facturador.ui.foundation.SoluxChoiceChip
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxPanelSkeleton
import com.danielitocode.facturador.ui.foundation.SoluxSpinningRefresh
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import com.danielitocode.facturador.ui.foundation.SoluxTextField
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import java.text.NumberFormat
import java.util.Locale
// ↓ tus imports de dominio / ViewModel / UiState (iguales a los de tu archivo original):
// AdjustmentType, ReservationMaterialLine, MaterialsUiState, JobMaterialsViewModel

@Composable
fun JobMaterialsPanel(
    reservationId: String,
    modifier: Modifier = Modifier,
    viewModel: JobMaterialsViewModel = koinViewModel(parameters = { parametersOf(reservationId) }),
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
        modifier = modifier,
    )
}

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
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val money = remember { NumberFormat.getCurrencyInstance(Locale("es", "US")) }
    val selectedProduct = state.products.find { it.id == state.selectedProductId }
    val productOptions = state.products.map { it.id to "${it.name} · ${it.unit}" }

    SoluxPanelCard(
        title = "Consumo real de materiales",
        subtitle = "Materiales utilizados en el trabajo · se incorporan al cierre",
        icon = Icons.Filled.Inventory2,
        modifier = modifier,
        action = {
            SoluxSpinningRefresh(
                spinning = state.isLoading,
                enabled = !state.isLoading && !state.isSaving,
                onClick = onRefresh,
            )
        },
    ) {
        if (state.isLoading) {
            SoluxPanelSkeleton(lines = 3)
            return@SoluxPanelCard
        }

        ProductPicker(
            selectedLabel = selectedProduct?.let { "${it.name} · ${it.unit}" },
            options = productOptions,
            onSelect = onProductSelected,
        )

        if (state.canEditPrices) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoluxTextField(
                    value = state.quantity,
                    onValueChange = onQuantityChange,
                    label = "Cantidad",
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                SoluxTextField(
                    value = state.unitCost,
                    onValueChange = onUnitCostChange,
                    label = "Precio real unitario (CUP)",
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        } else {
            SoluxTextField(
                value = state.quantity,
                onValueChange = onQuantityChange,
                label = "Cantidad",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }

        if (state.canEditPrices) Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AdjustmentType.entries.forEach { type ->
                SoluxChoiceChip(
                    label = when (type) {
                        AdjustmentType.NONE -> "Sin ajuste"
                        AdjustmentType.MARKUP -> "Sobrecargo"
                        AdjustmentType.DISCOUNT -> "Descuento"
                    },
                    selected = state.adjustmentType == type,
                    onClick = { onAdjustmentTypeChange(type) },
                    selectedContainer = when (type) {
                        AdjustmentType.DISCOUNT -> scheme.tertiaryContainer
                        AdjustmentType.MARKUP -> scheme.secondaryContainer
                        else -> scheme.primaryContainer
                    },
                    selectedContent = when (type) {
                        AdjustmentType.DISCOUNT -> scheme.onTertiaryContainer
                        AdjustmentType.MARKUP -> scheme.onSecondaryContainer
                        else -> scheme.onPrimaryContainer
                    },
                )
            }
        }

        if (state.canEditPrices) AnimatedVisibility(
            visible = state.adjustmentType != AdjustmentType.NONE,
            enter = expandVertically(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
        ) {
            SoluxTextField(
                value = state.adjustmentPercent,
                onValueChange = onAdjustmentPercentChange,
                label = "Porcentaje",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }

        if (state.canEditPrices) {
            SoluxTextField(
                value = state.notes,
                onValueChange = onNotesChange,
                label = "Nota (opcional)",
            )
        }

        SoluxSubmitButton(
            text = "Agregar material al trabajo",
            onClick = onAdd,
            enabled = state.canAdd,
            isLoading = state.isSaving,
            leadingIcon = Icons.Filled.Add,
        )

        SoluxMessageBanner(error = state.errorMessage, success = state.successMessage)

        if (state.materials.isEmpty()) {
            Text(
                text = "Todavía no hay materiales registrados en este trabajo.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        } else {
            Column(
                modifier = Modifier.animateContentSize(
                    spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.materials.forEachIndexed { index, line ->
                    // `key` hace que una línea nueva entre animada y las existentes no se reinicien.
                    key(line.id) {
                        SoluxStaggered(
                            index = index.coerceAtMost(5),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            MaterialLineRow(
                                line = line,
                                money = money,
                                onRemove = { onRemove(line.id) },
                                enabled = !state.isSaving,
                            )
                        }
                    }
                }
            }

            TotalRow(totalText = money.format(state.total))
        }
    }
}

/* ───────────────────────── Selector de producto ───────────────────────── */

@Composable
private fun ProductPicker(
    selectedLabel: String?,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "arrow",
    )
    val borderColor by animateColorAsState(
        targetValue = if (expanded) scheme.primary else scheme.outlineVariant,
        label = "picker-border",
    )

    Box(Modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = scheme.surface,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Inventory2,
                    contentDescription = null,
                    tint = if (expanded) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = selectedLabel ?: "Consumible del catálogo",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selectedLabel != null) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = arrowRotation },
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = scheme.surfaceContainerHigh,
        ) {
            if (options.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("Catálogo vacío") },
                    onClick = { expanded = false },
                )
            } else {
                options.forEach { (id, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            onSelect(id)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

/* ───────────────────────── Líneas y total ───────────────────────── */

@Composable
private fun MaterialLineRow(
    line: ReservationMaterialLine,
    money: NumberFormat,
    onRemove: () -> Unit,
    enabled: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = line.productName,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                )
                if (line.notes.isNotBlank()) {
                    Text(
                        text = line.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${line.quantity} ${line.unit} · ${money.format(line.unitCost)} · " +
                            when (line.adjustmentType) {
                                AdjustmentType.NONE -> "sin ajuste"
                                AdjustmentType.MARKUP -> "+${line.adjustmentPercent}%"
                                AdjustmentType.DISCOUNT -> "−${line.adjustmentPercent}%"
                            },
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = money.format(line.lineTotal),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.primary,
            )
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Eliminar",
                    tint = if (enabled) scheme.error else scheme.onSurface.copy(alpha = 0.38f),
                )
            }
        }
    }
}

@Composable
private fun TotalRow(totalText: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = scheme.primaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Total materiales",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onPrimaryContainer,
            )
            AnimatedContent(
                targetState = totalText,
                transitionSpec = {
                    (slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn()) togetherWith
                            (slideOutVertically { -it } + fadeOut())
                },
                label = "total",
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onPrimaryContainer,
                )
            }
        }
    }
}
