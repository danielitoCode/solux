package com.danielitocode.facturador.features.catalog.ui.screen

import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveFormLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogCategory
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemType
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogScope
import com.danielitocode.facturador.features.catalog.ui.viewmodel.CatalogEditorViewModel
import com.danielitocode.facturador.ui.foundation.SoluxBackdrop
import com.danielitocode.facturador.ui.foundation.SoluxChoiceChip
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPanelCard
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import com.danielitocode.facturador.ui.foundation.SoluxTextField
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

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.uploadPickedImage(uri)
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
        val busy = state.isSaving || state.isUploadingImage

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
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar")
                    }
                    Text(
                        text = if (state.isNew) "Nuevo ítem" else "Editar ítem",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            SoluxStaggered(index = 1) {
                SoluxPanelCard(
                    title = "Fotos",
                    icon = Icons.Filled.Image,
                    subtitle = if (state.imageUrls.isEmpty()) "Sin fotos todavía" else "${state.imageUrls.size} foto(s)",
                ) {
                    if (state.imageUrls.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.imageUrls.forEach { url ->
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
                    title = "Datos del ítem",
                    icon = Icons.Filled.Inventory2,
                ) {
                    SoluxTextField(
                        value = state.name,
                        onValueChange = viewModel::onName,
                        label = "Nombre",
                        enabled = !busy,
                    )
                    SoluxTextField(
                        value = state.shortDescription,
                        onValueChange = viewModel::onShortDescription,
                        label = "Descripción corta",
                        enabled = !busy,
                    )
                    SoluxTextField(
                        value = state.description,
                        onValueChange = viewModel::onDescription,
                        label = "Descripción",
                        singleLine = false,
                        minLines = 3,
                        enabled = !busy,
                    )
                    SoluxTextField(
                        value = state.price,
                        onValueChange = viewModel::onPrice,
                        label = "Precio (USD)",
                        enabled = !busy,
                    )
                    SoluxTextField(
                        value = state.provider,
                        onValueChange = viewModel::onProvider,
                        label = "Proveedor / marca",
                        enabled = !busy,
                    )
                    SoluxTextField(
                        value = state.sortOrder,
                        onValueChange = viewModel::onSortOrder,
                        label = "Orden",
                        enabled = !busy,
                    )
                }
            }

            SoluxStaggered(index = 3) {
                SoluxPanelCard(
                    title = "Clasificación",
                    icon = Icons.Filled.Category,
                ) {
                    Text("Tipo", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CatalogItemType.entries.forEach { t ->
                            SoluxChoiceChip(
                                label = if (t == CatalogItemType.PRODUCT) "Producto" else "Servicio",
                                selected = state.type == t,
                                onClick = { viewModel.onType(t) },
                                enabled = !busy,
                            )
                        }
                    }
                    Text("Categoría", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CatalogCategory.entries.forEach { c ->
                            SoluxChoiceChip(
                                label = c.labelEs,
                                selected = state.category == c,
                                onClick = { viewModel.onCategory(c) },
                                enabled = !busy,
                            )
                        }
                    }
                    Text("Alcance", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CatalogScope.entries.forEach { s ->
                            SoluxChoiceChip(
                                label = s.labelEs,
                                selected = state.scope == s,
                                onClick = { viewModel.onScope(s) },
                                enabled = !busy,
                            )
                        }
                    }
                }
            }

            SoluxStaggered(index = 4) {
                SoluxPanelCard(
                    title = "Publicación",
                    icon = Icons.Filled.Tune,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Activo")
                        Switch(
                            checked = state.isActive,
                            onCheckedChange = viewModel::onActive,
                            enabled = !busy,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Destacado")
                        Switch(
                            checked = state.isFeatured,
                            onCheckedChange = viewModel::onFeatured,
                            enabled = !busy,
                        )
                    }
                }
            }

            SoluxStaggered(index = 5) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SoluxMessageBanner(
                        error = state.errorMessage,
                        success = state.successMessage,
                    )
                    SoluxSubmitButton(
                        text = "Guardar",
                        onClick = { viewModel.save { onSaved() } },
                        enabled = !busy,
                        isLoading = state.isSaving,
                        leadingIcon = Icons.Filled.Save,
                    )
                }
            }
        }
}
    }
}
