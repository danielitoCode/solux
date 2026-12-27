package com.danielitocode.facturador.features.consumables

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveContent
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryUploader
import com.danielitocode.facturador.infrastructure.media.ImageCompressor
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order

@Serializable
data class ConsumableProductDto(
    val id: String,
    val name: String,
    val sku: String? = null,
    val category: String = "Consumibles",
    val unit: String = "unidad",
    val description: String = "",
    @SerialName("default_cost") val defaultCost: Double = 0.0,
    @SerialName("max_reported_price") val maxReportedPrice: Double = 0.0,
    @SerialName("default_markup_percent") val defaultMarkupPercent: Double = 0.0,
    val currency: String = "CUP",
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("is_support_material") val isSupportMaterial: Boolean = false,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class ConsumableProductInsert(
    val name: String,
    val sku: String? = null,
    val category: String,
    val unit: String,
    val description: String,
    @SerialName("default_cost") val defaultCost: Double,
    @SerialName("default_markup_percent") val defaultMarkupPercent: Double = 0.0,
    val currency: String = "CUP",
    @SerialName("created_by") val createdBy: String,
    @SerialName("is_support_material") val isSupportMaterial: Boolean = false
)

@Serializable
data class ConsumablePriceReportDto(
    val id: String,
    @SerialName("product_id") val productId: String,
    val provider: String,
    @SerialName("location_note") val locationNote: String = "",
    val price: Double,
    val currency: String,
    @SerialName("observed_at") val observedAt: String,
    @SerialName("evidence_url") val evidenceUrl: String? = null,
    val notes: String = "",
    @SerialName("reported_by") val reportedBy: String,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class ConsumablePriceReportInsert(
    @SerialName("product_id") val productId: String,
    val provider: String,
    @SerialName("location_note") val locationNote: String = "",
    val price: Double,
    val currency: String,
    @SerialName("evidence_url") val evidenceUrl: String? = null,
    val notes: String = "",
    @SerialName("reported_by") val reportedBy: String
)

private fun parseReportPrice(value: String): Double? =
    value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }

class ConsumablesRepository(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun products(): List<ConsumableProductDto> {
        clientProvider.assertConfigured()
        return client.from("consumable_products").select().decodeList()
    }

    suspend fun createProduct(row: ConsumableProductInsert): ConsumableProductDto {
        clientProvider.assertConfigured()
        return client.from("consumable_products").insert(row) { select() }.decodeSingle()
    }

    suspend fun priceReports(productId: String): List<ConsumablePriceReportDto> {
        clientProvider.assertConfigured()
        return client.from("consumable_price_reports").select {
            filter { eq("product_id", productId) }
            order("observed_at", Order.DESCENDING)
        }.decodeList()
    }

    suspend fun createPriceReport(row: ConsumablePriceReportInsert): ConsumablePriceReportDto {
        clientProvider.assertConfigured()
        return client.from("consumable_price_reports").insert(row) { select() }.decodeSingle()
    }
}

data class ConsumablesUiState(
    val products: List<ConsumableProductDto> = emptyList(),
    val reports: List<ConsumablePriceReportDto> = emptyList(),
    val loading: Boolean = false,
    val saving: Boolean = false,
    val message: String? = null
)

class ConsumablesViewModel(
    private val repository: ConsumablesRepository,
    private val imageCompressor: ImageCompressor,
    private val cloudinaryUploader: CloudinaryUploader
) : ViewModel() {
    private val mutableState = MutableStateFlow(ConsumablesUiState(loading = true))
    val state = mutableState.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            mutableState.update { it.copy(loading = true, message = null) }
            runCatching { repository.products() }
                .onSuccess { rows -> mutableState.update { it.copy(products = rows, loading = false) } }
                .onFailure { e -> mutableState.update { it.copy(loading = false, message = e.message ?: "Error al cargar consumibles") } }
        }
    }

    fun createProduct(row: ConsumableProductInsert) {
        viewModelScope.launch {
            mutableState.update { it.copy(saving = true, message = null) }
            runCatching { repository.createProduct(row) }
                .onSuccess { product -> mutableState.update { it.copy(products = it.products + product, saving = false, message = "Consumible registrado") } }
                .onFailure { e -> mutableState.update { it.copy(saving = false, message = e.message ?: "No se pudo registrar") } }
        }
    }

    fun uploadEvidence(uri: Uri, onUploaded: (String) -> Unit) {
        viewModelScope.launch {
            imageCompressor.compressUri(uri)
                .mapCatching { compressed ->
                    cloudinaryUploader.uploadImage(
                        bytes = compressed.bytes,
                        fileName = compressed.fileName,
                        mimeType = compressed.mimeType,
                        folder = "solux/consumable-price-reports"
                    ).getOrThrow()
                }
                .onSuccess { onUploaded(it.secureUrl) }
                .onFailure { error -> mutableState.update { it.copy(message = error.message ?: "No se pudo subir evidencia") } }
        }
    }

    fun loadPriceReports(productId: String) {
        viewModelScope.launch {
            Log.i("CONSUMABLE_REPORT", "Carga de historial de precios iniciada")
            runCatching { repository.priceReports(productId) }
                .onSuccess { rows ->
                    Log.i("CONSUMABLE_REPORT", "Historial de precios cargado")
                    mutableState.update { it.copy(reports = rows) }
                }
                .onFailure { e ->
                    Log.e("CONSUMABLE_REPORT", "Error al cargar historial de precios", e)
                    mutableState.update { it.copy(message = e.message ?: "No se pudo cargar historial") }
                }
        }
    }

    fun createPriceReport(row: ConsumablePriceReportInsert) {
        viewModelScope.launch {
            Log.i("CONSUMABLE_REPORT", "Inicio de registro de reporte de precio")
            mutableState.update { it.copy(saving = true, message = null) }
            runCatching { repository.createPriceReport(row) }
                .onSuccess { report ->
                    Log.i("CONSUMABLE_REPORT", "Reporte de precio registrado correctamente")
                    mutableState.update { it.copy(reports = listOf(report) + it.reports, saving = false, message = "Reporte de precio registrado") }
                }
                .onFailure { e ->
                    Log.e("CONSUMABLE_REPORT", "Error al registrar reporte de precio", e)
                    mutableState.update { it.copy(saving = false, message = e.message ?: "No se pudo registrar el reporte") }
                }
        }
    }
}

val consumablesModule = module {
    single { ConsumablesRepository(clientProvider = get()) }
    viewModel { ConsumablesViewModel(repository = get(), imageCompressor = get(), cloudinaryUploader = get()) }
}

@Composable
fun ConsumablesRoute(
    currentUserId: String,
    viewModel: ConsumablesViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var name by androidx.compose.runtime.remember { mutableStateOf("") }
    var sku by androidx.compose.runtime.remember { mutableStateOf("") }
    var category by androidx.compose.runtime.remember { mutableStateOf("Consumibles") }
    var unit by androidx.compose.runtime.remember { mutableStateOf("unidad") }
    var description by androidx.compose.runtime.remember { mutableStateOf("") }
    var cost by androidx.compose.runtime.remember { mutableStateOf("") }
    var isSupportMaterial by androidx.compose.runtime.remember { mutableStateOf(false) }
    var reportProductId by androidx.compose.runtime.remember { mutableStateOf("") }
    var reportProductName by androidx.compose.runtime.remember { mutableStateOf("") }
    var provider by androidx.compose.runtime.remember { mutableStateOf("") }
    var locationNote by androidx.compose.runtime.remember { mutableStateOf("") }
    var reportPrice by androidx.compose.runtime.remember { mutableStateOf("") }
    var evidenceUrl by androidx.compose.runtime.remember { mutableStateOf("") }
    var reportNotes by androidx.compose.runtime.remember { mutableStateOf("") }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.uploadEvidence(uri) { evidenceUrl = it }
    }

    var showProductDialog by androidx.compose.runtime.remember { mutableStateOf(false) }
    var showReportDialog by androidx.compose.runtime.remember { mutableStateOf(false) }

    AdaptiveContent(modifier = Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text("Consumibles", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = viewModel::refresh, enabled = !state.loading) { Text("Actualizar") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { showProductDialog = true },
                modifier = Modifier.weight(1f)
            ) { Text("Nuevo consumible") }
            Button(
                onClick = { showReportDialog = true },
                enabled = reportProductId.isNotBlank(),
                modifier = Modifier.weight(1f)
            ) { Text("Reportar precio") }
        }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (state.loading) Text("Cargando…")
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.products.forEach { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text("${item.category} · ${item.unit} · Coste base: ${item.defaultCost} CUP")
                        Text("Mayor avistamiento: ${item.maxReportedPrice} CUP", color = MaterialTheme.colorScheme.primary)
                        item.sku?.let { Text("SKU: $it") }
                        TextButton(onClick = {
                            reportProductId = item.id
                            reportProductName = item.name
                            provider = ""; locationNote = ""; reportPrice = ""
                            evidenceUrl = ""; reportNotes = ""
                            Log.i("CONSUMABLE_REPORT", "Consumible seleccionado para reporte")
                            viewModel.loadPriceReports(item.id)
                            showReportDialog = true
                        }) { Text("Reportar precio") }
                    }
                }
            }
        }
    }

    }
    if (showProductDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!state.saving) showProductDialog = false },
            title = { Text("Registrar consumible") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 400.dp).imePadding().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(sku, { sku = it }, label = { Text("SKU (opcional)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(category, { category = it }, label = { Text("Categoría") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(unit, { unit = it }, label = { Text("Unidad") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(description, { description = it }, label = { Text("Descripción") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(cost, { cost = it }, label = { Text("Coste inicial (CUP)") }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = isSupportMaterial, onCheckedChange = { isSupportMaterial = it })
                        Text("Material de soporte")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && category.isNotBlank() && unit.isNotBlank() &&
                        (cost.toDoubleOrNull()?.let { it >= 0.0 } == true) && !state.saving,
                    onClick = {
                        viewModel.createProduct(ConsumableProductInsert(
                            name = name.trim(), sku = sku.trim().ifBlank { null }, category = category.trim(),
                            unit = unit.trim(), description = description.trim(), defaultCost = cost.toDouble(),
                            createdBy = currentUserId, isSupportMaterial = isSupportMaterial
                        ))
                        name = ""; sku = ""; description = ""; cost = ""; isSupportMaterial = false
                        showProductDialog = false
                    }
                ) { Text(if (state.saving) "Guardando…" else "Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showProductDialog = false }, enabled = !state.saving) { Text("Cancelar") }
            }
        )
    }

    if (showReportDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!state.saving) showReportDialog = false },
            title = { Text("Reporte de precio") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 400.dp).imePadding().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Consumible: $reportProductName", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(provider, { provider = it }, label = { Text("Proveedor / vendedor (opcional)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(locationNote, { locationNote = it }, label = { Text("Lugar de avistamiento") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(reportPrice, { reportPrice = it }, label = { Text("Precio (CUP)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(reportNotes, { reportNotes = it }, label = { Text("Notas") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !state.saving
                    ) { Text(if (evidenceUrl.isBlank()) "Adjuntar foto" else "Evidencia adjunta") }
                    if (state.reports.isNotEmpty()) {
                        Text("Historial de precios", style = MaterialTheme.typography.titleSmall)
                        state.reports.forEach { report ->
                            Text("${report.price} CUP · ${report.observedAt}")
                            if (report.locationNote.isNotBlank()) Text("Lugar: ${report.locationNote}")
                            if (report.provider.isNotBlank()) Text("Vendedor: ${report.provider}")
                            if (report.notes.isNotBlank()) Text(report.notes, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = reportProductId.isNotBlank() && parseReportPrice(reportPrice) != null &&
                        !state.saving,
                    onClick = {
                        val parsedPrice = parseReportPrice(reportPrice) ?: return@TextButton
                        Log.i("CONSUMABLE_REPORT", "Pulsado guardar reporte de precio")
                        viewModel.createPriceReport(ConsumablePriceReportInsert(
                            productId = reportProductId.trim(),
                            provider = provider.trim().ifBlank { "No especificado" },
                            locationNote = locationNote.trim(), price = parsedPrice, currency = "CUP",
                            evidenceUrl = evidenceUrl.trim().ifBlank { null }, notes = reportNotes.trim(),
                            reportedBy = currentUserId
                        ))
                        provider = ""; locationNote = ""; reportPrice = ""; evidenceUrl = ""; reportNotes = ""
                        showReportDialog = false
                    }
                ) { Text(if (state.saving) "Guardando…" else "Guardar reporte") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }, enabled = !state.saving) { Text("Cerrar") }
            }
        )
    }
}
