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
import androidx.compose.material3.Button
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
    viewModel: ProjectEditorViewModel = koinViewModel(parameters = { parametersOf(projectId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.uploadPickedImage(uri)
    }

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
            if (state.isNew) "Nuevo proyecto" else "Editar proyecto",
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
                            enabled = !state.isUploadingImage && !state.isSaving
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
            enabled = !state.isUploadingImage && !state.isSaving,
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
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.slug,
            onValueChange = viewModel::onSlug,
            label = { Text("Slug (URL)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.location,
            onValueChange = viewModel::onLocation,
            label = { Text("Ubicación") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.category,
            onValueChange = viewModel::onCategory,
            label = { Text("Categoría") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.systemName,
            onValueChange = viewModel::onSystemName,
            label = { Text("Nombre del sistema") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.capacityKw,
            onValueChange = viewModel::onCapacityKw,
            label = { Text("Capacidad (kW)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.panels,
            onValueChange = viewModel::onPanels,
            label = { Text("Paneles") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.inverter,
            onValueChange = viewModel::onInverter,
            label = { Text("Inversor") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSaving
        )
        OutlinedTextField(
            value = state.battery,
            onValueChange = viewModel::onBattery,
            label = { Text("Batería") },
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

        Text("Layout web", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProjectLayout.entries.forEach { layout ->
                FilterChip(
                    selected = state.layout == layout,
                    onClick = { viewModel.onLayout(layout) },
                    label = { Text(layout.labelEs) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Publicado en web")
            Switch(checked = state.isPublished, onCheckedChange = viewModel::onPublished)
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
            enabled = !state.isSaving && !state.isUploadingImage,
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
