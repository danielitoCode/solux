package com.danielitocode.facturador.features.catalog.ui.screen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogCategory
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemType
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogScope
import com.danielitocode.facturador.features.catalog.ui.viewmodel.CatalogEditorViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun CatalogEditorRoute(
    itemId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: CatalogEditorViewModel = koinViewModel(parameters = { parametersOf(itemId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (state.isNew) "Nuevo ítem" else "Editar ítem",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = state.name,
            onValueChange = viewModel::onName,
            label = { Text("Nombre") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.shortDescription,
            onValueChange = viewModel::onShortDescription,
            label = { Text("Descripción corta") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.description,
            onValueChange = viewModel::onDescription,
            label = { Text("Descripción") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.price,
            onValueChange = viewModel::onPrice,
            label = { Text("Precio (USD)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.provider,
            onValueChange = viewModel::onProvider,
            label = { Text("Proveedor / marca") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )

        Text("Tipo", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogItemType.entries.forEach { t ->
                FilterChip(
                    selected = state.type == t,
                    onClick = { viewModel.onType(t) },
                    label = { Text(if (t == CatalogItemType.PRODUCT) "Producto" else "Servicio") }
                )
            }
        }

        Text("Categoría", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CatalogCategory.entries.forEach { c ->
                FilterChip(
                    selected = state.category == c,
                    onClick = { viewModel.onCategory(c) },
                    label = { Text(c.labelEs) }
                )
            }
        }

        Text("Alcance", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CatalogScope.entries.forEach { s ->
                FilterChip(
                    selected = state.scope == s,
                    onClick = { viewModel.onScope(s) },
                    label = { Text(s.labelEs) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Activo")
            Switch(checked = state.isActive, onCheckedChange = viewModel::onActive)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Destacado")
            Switch(checked = state.isFeatured, onCheckedChange = viewModel::onFeatured)
        }

        OutlinedTextField(
            value = state.sortOrder,
            onValueChange = viewModel::onSortOrder,
            label = { Text("Orden") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )

        if (state.errorMessage != null) {
            Text(state.errorMessage!!, color = MaterialTheme.colorScheme.error)
        }
        if (state.successMessage != null) {
            Text(state.successMessage!!, color = MaterialTheme.colorScheme.primary)
        }

        Button(
            onClick = { viewModel.save { onSaved() } },
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
            } else {
                Text("Guardar")
            }
        }
        TextButton(onClick = onBack) { Text("Cerrar") }
    }
}
