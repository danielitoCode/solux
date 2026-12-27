package com.danielitocode.facturador.features.projects.ui.screen

import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveFormLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.danielitocode.facturador.features.projects.domain.entities.ProjectLayout
import com.danielitocode.facturador.features.projects.ui.viewmodel.ProjectEditorViewModel
import com.danielitocode.facturador.ui.foundation.SoluxBackdrop
import com.danielitocode.facturador.ui.foundation.SoluxChoiceChip
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import com.danielitocode.facturador.ui.foundation.SoluxTextField
import com.danielitocode.facturador.ui.foundation.SoluxTone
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
            },
        )
    }

    Box(Modifier.fillMaxSize()) {
        SoluxBackdrop()

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Cargando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return
        }

        val scheme = MaterialTheme.colorScheme
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val busy = state.isSaving || state.isDeleting || state.isUploadingImage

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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = onBack,
                        enabled = !busy,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar")
                    }
                    Text(
                        text = if (state.isNew) "Nueva instalación" else "Editar instalación",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            SoluxStaggered(index = 1) {
                SoluxPanelCard(
                    title = "Galería",
                    icon = Icons.Filled.Image,
                    subtitle = if (state.gallery.isEmpty()) "Sin fotos" else "${state.gallery.size} foto(s)",
                ) {
                    if (state.gallery.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.gallery.forEach { url ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(url)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(96.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                    TextButton(
                                        onClick = { viewModel.removeImage(url) },
                                        enabled = !busy,
                                    ) { Text("Quitar") }
                                }
                            }
                        }
                    }
                    SoluxSubmitButton(
                        text = if (state.isUploadingImage) "Subiendo…" else "Añadir foto",
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !busy,
                        isLoading = state.isUploadingImage,
                        leadingIcon = Icons.Filled.AddPhotoAlternate,
                    )
                }
            }

            SoluxStaggered(index = 2) {
                SoluxPanelCard(
                    title = "Datos de la instalación",
                    icon = Icons.Filled.Description,
                ) {
                    SoluxTextField(value = state.title, onValueChange = viewModel::onTitle, label = "Título", enabled = !busy)
                    SoluxTextField(value = state.slug, onValueChange = viewModel::onSlug, label = "Slug (URL)", enabled = !busy)
                    SoluxTextField(value = state.location, onValueChange = viewModel::onLocation, label = "Ubicación", enabled = !busy)
                    SoluxTextField(value = state.category, onValueChange = viewModel::onCategory, label = "Tipo de instalación", enabled = !busy)
                    SoluxTextField(value = state.systemName, onValueChange = viewModel::onSystemName, label = "Sistema / modelo", enabled = !busy)
                    SoluxTextField(value = state.capacityKw, onValueChange = viewModel::onCapacityKw, label = "Potencia instalada (kW)", enabled = !busy)
                    SoluxTextField(value = state.panels, onValueChange = viewModel::onPanels, label = "Paneles", enabled = !busy)
                    SoluxTextField(value = state.inverter, onValueChange = viewModel::onInverter, label = "Inversor", enabled = !busy)
                    SoluxTextField(value = state.battery, onValueChange = viewModel::onBattery, label = "Batería / respaldo", enabled = !busy)
                    SoluxTextField(
                        value = state.description,
                        onValueChange = viewModel::onDescription,
                        label = "Descripción técnica y alcance",
                        singleLine = false,
                        minLines = 3,
                        enabled = !busy,
                    )
                    SoluxTextField(value = state.sortOrder, onValueChange = viewModel::onSortOrder, label = "Orden en listados", enabled = !busy)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Publicado en web")
                        Switch(
                            checked = state.isPublished,
                            onCheckedChange = viewModel::onPublished,
                            enabled = !busy,
                        )
                    }
                }
            }

            SoluxStaggered(index = 3) {
                SoluxPanelCard(
                    title = "Disposición visual (web)",
                    icon = Icons.Filled.ViewQuilt,
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProjectLayout.entries.forEach { layout ->
                            SoluxChoiceChip(
                                label = layout.labelEs,
                                selected = state.layout == layout,
                                onClick = { viewModel.onLayout(layout) },
                                enabled = !busy,
                            )
                        }
                    }
                }
            }

            SoluxStaggered(index = 4) {
                SoluxPanelCard(
                    title = "Características técnicas",
                    icon = Icons.Filled.Science,
                    subtitle = "Pares nombre / valor. Las filas vacías no se guardan.",
                ) {
                    state.specifications.forEachIndexed { index, spec ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SoluxTextField(
                                value = spec.label,
                                onValueChange = { viewModel.updateSpecLabel(index, it) },
                                label = "Nombre",
                                modifier = Modifier.weight(1f),
                                enabled = !busy,
                            )
                            SoluxTextField(
                                value = spec.value,
                                onValueChange = { viewModel.updateSpecValue(index, it) },
                                label = "Valor",
                                modifier = Modifier.weight(1f),
                                enabled = !busy,
                            )
                            TextButton(
                                onClick = { viewModel.removeSpec(index) },
                                enabled = !busy,
                            ) { Text("Quitar") }
                        }
                    }
                    SoluxSubmitButton(
                        text = "Añadir característica",
                        onClick = viewModel::addSpec,
                        enabled = !busy,
                    )
                }
            }

            SoluxStaggered(index = 5) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SoluxMessageBanner(
                        error = state.errorMessage,
                        success = state.successMessage,
                    )
                    SoluxSubmitButton(
                        text = "Guardar proyecto",
                        onClick = { viewModel.save { onSaved() } },
                        enabled = !busy,
                        isLoading = state.isSaving,
                        leadingIcon = Icons.Filled.Save,
                    )
                    if (!state.isNew) {
                        SoluxSubmitButton(
                            text = "Eliminar proyecto",
                            onClick = { showDeleteConfirm = true },
                            enabled = !busy,
                            isLoading = state.isDeleting,
                            tone = SoluxTone.Danger,
                            leadingIcon = Icons.Filled.Delete,
                        )
                    }
                }
            }
        }
}
    }
}
