package com.danielitocode.facturador.features.finance.ui.screen

import android.content.ClipData
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.data.dto.ReservationDto
import com.danielitocode.facturador.features.reservations.data.mapper.toMaterialLine
import com.danielitocode.facturador.features.reservations.data.mapper.toCustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.infrastructure.cache.toCloseoutPreview
import com.danielitocode.facturador.infrastructure.cache.toInvoiceSnapshotJson
import com.danielitocode.facturador.infrastructure.cache.toReservation
import com.danielitocode.facturador.infrastructure.cache.InvoiceSnapshotEntity
import com.danielitocode.facturador.infrastructure.cache.InvoiceDocumentIndexEntity
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationWorkRemoteDataSource
import com.danielitocode.facturador.infrastructure.pdf.InvoicePdfGenerator
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
fun InvoiceHistoryRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val database: FacturadorDatabase = koinInject()
    val getSessionUser: GetSessionUserUseCase = koinInject()
    val closeoutRemote: ReservationWorkRemoteDataSource = koinInject()
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf(emptyList<InvoiceHistoryEntry>()) }
    val generator = remember { InvoicePdfGenerator() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        loading = true
        errorMessage = null
        try {
            val user = getSessionUser().getOrThrow()
                ?: error("Sesión no disponible")
            entries = withContext(Dispatchers.IO) {
                val reservations = database.reservationCacheDao().listAll(user.id)
                    .associateBy { it.id }
                val indexDao = database.invoiceDocumentIndexDao()
                val snapshotDao = database.invoiceSnapshotDao()
                runCatching {
                    val remoteRows = closeoutRemote.listConfirmedJobCloseouts()
                        .filter { it.reservationId.isNotBlank() && !it.materialsConfirmedAt.isNullOrBlank() }
                    val synced = remoteRows.map { closeout ->
                        val reservation = closeout.reservationSnapshot?.toReservation()
                            ?: closeoutRemote.getInvoiceReservation(closeout.reservationId)?.toInvoiceReservation()
                            ?: reservations[closeout.reservationId]?.let { cached ->
                                Reservation(
                                    id = cached.id,
                                    trackingCode = cached.trackingCode,
                                    customerName = cached.customerName,
                                    customerEmail = cached.customerEmail,
                                    customerPhone = cached.customerPhone,
                                    serviceCategory = cached.serviceCategory,
                                    preferredDate = cached.preferredDate,
                                    preferredTimeSlot = cached.preferredTimeSlot,
                                    address = cached.address,
                                    notes = cached.notes,
                                    status = ReservationStatus.fromDb(cached.status),
                                    assignedTo = cached.assignedTo,
                                    source = cached.source,
                                    intent = cached.intent,
                                    createdAt = cached.createdAt,
                                    updatedAt = cached.updatedAt
                                )
                            }
                        val labor = (closeout.laborSnapshot
                            ?: closeoutRemote.getJobLabor(closeout.reservationId)).map { it.toDomain() }
                        val preview = CloseoutPreview(
                            materials = closeout.materialConsumptionSnapshot.map { it.toMaterialLine() },
                            labor = labor,
                            closeout = closeout.toDomain(),
                            customerMaterials = closeout.customerMaterialsSnapshot.map {
                                it.toCustomerProvidedMaterial()
                            }
                        )
                        snapshotDao.upsert(
                            InvoiceSnapshotEntity(
                                reservationId = closeout.reservationId,
                                snapshotJson = preview.toInvoiceSnapshotJson(reservation)
                            )
                        )
                        InvoiceDocumentIndexEntity(
                            reservationId = closeout.reservationId,
                            accessUserId = user.id,
                            closeoutId = closeout.id,
                            closedAt = closeout.closedAt,
                            totalCharge = closeout.totalCharge,
                            materialsConfirmedBy = closeout.materialsConfirmedBy,
                            materialsConfirmedAt = closeout.materialsConfirmedAt.orEmpty()
                        )
                    }
                    indexDao.clearForUser(user.id)
                    synced.forEach(indexDao::upsert)
                }
                val snapshots = snapshotDao.listAll().associateBy { it.reservationId }
                indexDao.listForUser(user.id).mapNotNull { metadata ->
                    val reservationCache = reservations[metadata.reservationId]
                    val cachedSnapshot = snapshots[metadata.reservationId]
                    val preview = cachedSnapshot?.toCloseoutPreview()
                    val snapshotReservation = cachedSnapshot?.toReservation()
                    val reservation = snapshotReservation ?: reservationCache?.let { cached -> Reservation(
                        id = cached.id,
                        trackingCode = cached.trackingCode,
                        customerName = cached.customerName,
                        customerEmail = cached.customerEmail,
                        customerPhone = cached.customerPhone,
                        serviceCategory = cached.serviceCategory,
                        preferredDate = cached.preferredDate,
                        preferredTimeSlot = cached.preferredTimeSlot,
                        address = cached.address,
                        notes = cached.notes,
                        status = ReservationStatus.fromDb(cached.status),
                        assignedTo = cached.assignedTo,
                        source = cached.source,
                        intent = cached.intent,
                        createdAt = cached.createdAt,
                        updatedAt = cached.updatedAt
                    ) }
                    InvoiceHistoryEntry(
                        reservationId = metadata.reservationId,
                        trackingCode = reservation?.trackingCode ?: metadata.reservationId,
                        customerName = reservation?.customerName ?: "Trabajo cerrado",
                        serviceCategory = reservation?.serviceCategory ?: "Servicio",
                        closedAt = metadata.closedAt,
                        total = metadata.totalCharge,
                        pdf = generator.existingFile(context.filesDir, metadata.reservationId),
                        reservation = reservation,
                        preview = preview
                    )
                }
            }
        } catch (failure: Exception) {
            errorMessage = failure.message ?: "No se pudo cargar el historial."
        } finally {
            loading = false
        }
    }

    val filtered = remember(entries, query) {
        val term = query.trim().lowercase(Locale.ROOT)
        if (term.isBlank()) entries else entries.filter {
            it.customerName.lowercase(Locale.ROOT).contains(term) ||
                it.trackingCode.lowercase(Locale.ROOT).contains(term) ||
                it.reservationId.lowercase(Locale.ROOT).contains(term)
        }
    }
    val money = remember { NumberFormat.getCurrencyInstance(Locale("es", "US")) }

    InvoiceHistoryContent(
        query = query,
        onQueryChange = { query = it },
        loading = loading,
        error = errorMessage,
        entries = filtered,
        money = money,
        onBack = onBack,
        onOpen = { entry ->
            scope.launch {
                try {
                    val pdf = withContext(Dispatchers.IO) {
                        if (entry.pdf.isFile) entry.pdf
                        else {
                            val reservation = entry.reservation ?: error("Datos del trabajo no disponibles en este dispositivo.")
                            val preview = entry.preview ?: error("Snapshot de factura no disponible en este dispositivo.")
                            generator.generate(context.filesDir, reservation, preview)
                        }
                    }
                    sharePdf(context, pdf)
                } catch (failure: Exception) {
                    errorMessage = failure.message ?: "No se pudo preparar el PDF."
                }
            }
        }
    )
}

private data class InvoiceHistoryEntry(
    val reservationId: String,
    val trackingCode: String,
    val customerName: String,
    val serviceCategory: String,
    val closedAt: String,
    val total: Double,
    val pdf: File,
    val reservation: Reservation?,
    val preview: CloseoutPreview?
)

private fun sharePdf(context: android.content.Context, file: File) {
    check(file.isFile) { "PDF no disponible en este dispositivo." }
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir factura PDF"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InvoiceHistoryContent(
    query: String,
    onQueryChange: (String) -> Unit,
    loading: Boolean,
    error: String?,
    entries: List<InvoiceHistoryEntry>,
    money: NumberFormat,
    onBack: () -> Unit,
    onOpen: (InvoiceHistoryEntry) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Historial de facturas") },
                navigationIcon = {
                    androidx.compose.material3.TextButton(onClick = onBack) { Text("Volver") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Buscar cliente, trabajo o referencia") },
                singleLine = true
            )
            when {
                loading -> CircularProgressIndicator()
                error != null -> Text(error, color = MaterialTheme.colorScheme.error)
                entries.isEmpty() -> Text(
                    "No hay facturas confirmadas disponibles en este dispositivo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(entries, key = { it.reservationId }) { entry ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(entry.customerName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${entry.trackingCode} · ${entry.serviceCategory}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("Cierre: ${entry.closedAt}", style = MaterialTheme.typography.bodySmall)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(money.format(entry.total), style = MaterialTheme.typography.titleMedium)
                                    Button(onClick = { onOpen(entry) }, enabled = entry.pdf.isFile || (entry.preview != null && entry.reservation != null)) {
                                        Text(
                                            when {
                                                entry.pdf.isFile -> "Compartir PDF"
                                                entry.preview != null && entry.reservation != null -> "Regenerar PDF"
                                                else -> "Metadatos sincronizados"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun com.danielitocode.facturador.features.reservations.data.dto.InvoiceReservationSnapshotDto.toReservation(): Reservation =
    Reservation(
        id = id,
        trackingCode = trackingCode,
        customerName = customerName,
        customerEmail = customerEmail,
        customerPhone = customerPhone,
        serviceCategory = serviceCategory,
        preferredDate = preferredDate,
        preferredTimeSlot = preferredTimeSlot,
        address = address,
        notes = notes,
        status = ReservationStatus.fromDb(status),
        assignedTo = assignedTo,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

private fun ReservationDto.toInvoiceReservation(): Reservation =
    Reservation(
        id = id,
        trackingCode = trackingCode,
        customerName = customerName,
        customerEmail = customerEmail,
        customerPhone = customerPhone,
        serviceCategory = serviceCategory,
        preferredDate = preferredDate,
        preferredTimeSlot = preferredTimeSlot,
        address = address,
        notes = notes,
        status = ReservationStatus.fromDb(status),
        assignedTo = assignedTo,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
