package com.danielitocode.facturador.features.projects.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.danielitocode.facturador.features.projects.domain.entities.ProjectLayout
import com.danielitocode.facturador.features.projects.ui.viewmodel.ProjectEditorViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun ProjectEditorRoute(
    projectId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit = onBack,
    viewModel: ProjectEditorViewModel = koinViewModel(parameters = { parametersOf(projectId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.uploadPickedImage(uri)
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar proyecto") },
            text = {
                Text(
                    "¿Eliminar \"${state.title.ifBlank { "este proyecto" }}\"? " +
                        "Dejará de mostrarse en la web y no se puede deshacer."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.delete(onDeleted)
                    }
                ) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
            }
        )
    }

    if (state.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val busy = state.isSaving || state.isDeleting || state.isUploadingImage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (state.isNew) "Nueva instalación" else "Editar instalación",
            style = MaterialTheme.typography.headlineSmall
        )

        Text("Galería", style = MaterialTheme.typography.titleSmall)
        if (state.gallery.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.gallery.forEach { url ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(url)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            modifier = Modifier.size(96.dp),
                            contentScale = ContentScale.Crop
                        )
                        TextButton(
                            onClick = { viewModel.removeImage(url) },
                            enabled = !busy
                        ) { Text("Quitar") }
                    }
                }
            }
        } else {
            Text(
                "Sin fotos",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedButton(
            onClick = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.isUploadingImage) {
                CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
            } else {
                Text("Añadir foto (comprimir + Cloudinary)")
            }
        }

        OutlinedTextField(
            value = state.title,
            onValueChange = viewModel::onTitle,
            label = { Text("Título") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !busy
        )
        OutlinedTextField(
            value = state.slug,
            onValueChange = viewModel::onSlug,
            label = { Text("Slug (URL)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !busy
        )
        OutlinedTextField(
            value = state.location,
            onValueChange = viewModel::onLocation,
            label = { Text("Ubicación") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !busy
        )
        OutlinedTextField(
            value = state.category,
            onValueChange = viewModel::onCategory,
            label = { Text("Tipo de instalación") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !busy
        )
        OutlinedTextField(
            value = state.systemName,
            onValueChange = viewModel::onSystemName,
            label = { Text("Sistema / modelo") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !busy
        )
        OutlinedTextField(
            value = state.capacityKw,
            onValueChange = viewModel::onCapacityKw,
            label = { Text("Potencia instalada (kW)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !busy
        )
        OutlinedTextField(
            value = state.panels,
            onValueChange = viewModel::onPanels,
            label = { Text("Paneles") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy
        )
        OutlinedTextField(
            value = state.inverter,
            onValueChange = viewModel::onInverter,
            label = { Text("Inversor") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy
        )
        OutlinedTextField(
            value = state.battery,
            onValueChange = viewModel::onBattery,
            label = { Text("Batería / respaldo") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy
        )
        OutlinedTextField(
            value = state.description,
            onValueChange = viewModel::onDescription,
            label = { Text("Descripción técnica y alcance") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            enabled = !busy
        )

        Text("Disposición visual (web)", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProjectLayout.entries.forEach { layout ->
                FilterChip(
                    selected = state.layout == layout,
                    onClick = { viewModel.onLayout(layout) },
                    enabled = !busy,
                    label = { Text(layout.labelEs) }
                )
            }
        }

        Text("Características técnicas", style = MaterialTheme.typography.titleSmall)
        Text(
            "Pares nombre / valor (ej. Potencia FV · 3,3 kW). Las filas vacías no se guardan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        state.specifications.forEachIndexed { index, spec ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = spec.label,
                    onValueChange = { viewModel.updateSpecLabel(index, it) },
                    label = { Text("Nombre") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = !busy
                )
                OutlinedTextField(
                    value = spec.value,
                    onValueChange = { viewModel.updateSpecValue(index, it) },
                    label = { Text("Valor") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = !busy
                )
                TextButton(
                    onClick = { viewModel.removeSpec(index) },
                    enabled = !busy
                ) { Text("Quitar") }
            }
        }
        OutlinedButton(
            onClick = viewModel::addSpec,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Añadir característica")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Publicado en web")
            Switch(
                checked = state.isPublished,
                onCheckedChange = viewModel::onPublished,
                enabled = !busy
            )
        }

        OutlinedTextField(
            value = state.sortOrder,
            onValueChange = viewModel::onSortOrder,
            label = { Text("Orden en listados") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !busy
        )

        if (state.errorMessage != null) {
            Text(state.errorMessage!!, color = MaterialTheme.colorScheme.error)
        }
        if (state.successMessage != null) {
            Text(state.successMessage!!, color = MaterialTheme.colorScheme.primary)
        }

        Button(
            onClick = { viewModel.save { onSaved() } },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
            } else {
                Text("Guardar proyecto")
            }
        }

        if (!state.isNew) {
            Button(
                onClick = { showDeleteConfirm = true },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isDeleting) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Eliminar proyecto")
                }
            }
        }

        TextButton(onClick = onBack, enabled = !busy) { Text("Cerrar") }
    }
}
