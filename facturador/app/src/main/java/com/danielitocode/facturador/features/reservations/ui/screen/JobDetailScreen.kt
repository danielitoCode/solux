package com.danielitocode.facturador.features.reservations.ui.screen

import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.ui.model.labelEs
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobDetailViewModel
import com.danielitocode.facturador.features.reservations.ui.screen.LaborEstimateEditorPanel
import com.danielitocode.facturador.features.reservations.ui.screen.ConsumableEstimateEditorPanel
import com.danielitocode.facturador.ui.foundation.SoluxBackdrop
import com.danielitocode.facturador.ui.foundation.SoluxChoiceChip
import com.danielitocode.facturador.ui.foundation.SoluxHeroIcon
import com.danielitocode.facturador.ui.foundation.SoluxMessageBanner
import com.danielitocode.facturador.ui.foundation.SoluxPillButton
import com.danielitocode.facturador.ui.foundation.SoluxSkeletonBar
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.foundation.SoluxSubmitButton
import com.danielitocode.facturador.ui.foundation.SoluxTextField
import com.danielitocode.facturador.ui.foundation.rememberSoluxShimmer
import com.danielitocode.facturador.ui.theme.SoluxTheme
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun JobDetailRoute(
    jobId: String,
    onBack: () -> Unit,
    viewModel: JobDetailViewModel = koinViewModel(parameters = { parametersOf(jobId) })
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    JobDetailScreen(
        isLoading = state.isLoading,
        isSaving = state.isSaving,
        isEngineer = state.isEngineer,
        canEditConsumables = state.canEditConsumables,
        canEditBudget = state.canEditBudget,
        canWriteStatus = state.canWriteStatus,
        job = state.job,
        notesDraft = state.notesDraft,
        errorMessage = state.errorMessage,
        successMessage = state.successMessage,
        onNotesChange = viewModel::onNotesChange,
        onSaveNotes = viewModel::saveNotes,
        onChangeStatus = viewModel::changeStatus,
        onRetry = viewModel::load,
        onJobMutated = viewModel::load,
        onBack = onBack
    )
}


private enum class DetailState { Loading, NotFound, Content }

@Composable
fun JobDetailScreen(
    isLoading: Boolean,
    isSaving: Boolean,
    isEngineer: Boolean,
    canEditConsumables: Boolean,
    canEditBudget: Boolean = false,
    canWriteStatus: Boolean = false,
    job: Reservation?,
    notesDraft: String,
    errorMessage: String?,
    successMessage: String? = null,
    onNotesChange: (String) -> Unit,
    onSaveNotes: () -> Unit,
    onChangeStatus: (ReservationStatus) -> Unit,
    onRetry: () -> Unit,
    onJobMutated: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screenState = when {
        isLoading -> DetailState.Loading
        job == null -> DetailState.NotFound
        else -> DetailState.Content
    }

    Box(modifier.fillMaxSize()) {
        SoluxBackdrop()

        AnimatedContent(
            targetState = screenState,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 60)) +
                        scaleIn(
                            initialScale = 0.97f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessLow,
                            ),
                        )) togetherWith fadeOut(tween(120))
            },
            modifier = Modifier.fillMaxSize(),
            label = "detail-state",
        ) { target ->
            when (target) {
                DetailState.Loading -> DetailSkeleton(onBack = onBack)

                DetailState.NotFound -> NotFoundState(
                    message = errorMessage ?: "Trabajo no encontrado",
                    onRetry = onRetry,
                    onBack = onBack,
                )

                DetailState.Content -> if (job != null) {
                    DetailContent(
                        job = job,
                        isSaving = isSaving,
                        isEngineer = isEngineer,
                        canEditConsumables = canEditConsumables,
                        canEditBudget = canEditBudget,
                        canWriteStatus = canWriteStatus,
                        notesDraft = notesDraft,
                        errorMessage = errorMessage,
                        successMessage = successMessage,
                        onNotesChange = onNotesChange,
                        onSaveNotes = onSaveNotes,
                        onChangeStatus = onChangeStatus,
                        onJobMutated = onJobMutated,
                        onBack = onBack,
                    )
                }
            }
        }
    }
}

/* ───────────────────────── Contenido ───────────────────────── */

@Composable
private fun DetailContent(
    job: Reservation,
    isSaving: Boolean,
    isEngineer: Boolean,
    canEditConsumables: Boolean,
    canEditBudget: Boolean,
    canWriteStatus: Boolean,
    notesDraft: String,
    errorMessage: String?,
    successMessage: String?,
    onNotesChange: (String) -> Unit,
    onSaveNotes: () -> Unit,
    onChangeStatus: (ReservationStatus) -> Unit,
    onJobMutated: () -> Unit,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val terminal = job.status == ReservationStatus.COMPLETED ||
            job.status == ReservationStatus.CANCELLED
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val infoItems = listOf(
        InfoItem(Icons.Filled.Phone, "Teléfono", job.customerPhone.ifBlank { "—" }),
        InfoItem(Icons.Filled.Email, "Email", job.customerEmail.ifBlank { "—" }),
        InfoItem(Icons.Filled.LocationOn, "Dirección", job.address.ifBlank { "—" }),
        InfoItem(Icons.Filled.Build, "Servicio", job.serviceCategory.ifBlank { "—" }),
        InfoItem(
            Icons.Filled.Event,
            "Agenda",
            listOf(job.preferredDate, job.preferredTimeSlot)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { "—" },
        ),
        InfoItem(Icons.Filled.Info, "Origen / intent", "${job.source} · ${job.intent}"),
    )

AdaptiveContent(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Barra superior
        SoluxStaggered(index = 0, modifier = Modifier.fillMaxWidth()) {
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
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar detalle")
                }
                Text(
                    text = "Detalle del trabajo",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        // Hero: código, estado y cliente
        SoluxStaggered(index = 1, modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = scheme.surfaceContainer,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(SoluxTheme.extra.brandGradient),
                    )
                    Column(Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = job.trackingCode,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.primary,
                            )
                            StatusBadge(job.status)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = job.customerName,
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // Datos
        SoluxStaggered(index = 2, modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    infoItems.forEachIndexed { index, item ->
                        InfoRow(item)
                        if (index != infoItems.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = scheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }

        // Asignaciones: admin gestiona Ingeniero; Ingeniero gestiona operadores.
        SoluxStaggered(index = 3, modifier = Modifier.fillMaxWidth()) {
            WorkAssignmentPanel(reservationId = job.id)
        }

        // Presupuesto de mano de obra: solo Ingeniero responsable.
        if (isEngineer && !terminal) {
            SoluxStaggered(index = 4, modifier = Modifier.fillMaxWidth()) {
                LaborEstimateEditorPanel(reservationId = job.id)
            }
        }

        // Previsión de consumibles visible para todo el equipo; escritura controlada por permisos internos del panel.
        SoluxStaggered(index = 4, modifier = Modifier.fillMaxWidth()) {
            ConsumableEstimateEditorPanel(reservationId = job.id)
        }

        // Cotización preliminar para cliente. No sustituye consumo real ni factura final.
        if (!terminal) {
            SoluxStaggered(index = 5, modifier = Modifier.fillMaxWidth()) {
                CustomerQuotationPanel(reservation = job)
            }
        }

        // Estado
        SoluxStaggered(index = 5, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Estado",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                )
                if (isEngineer && canWriteStatus) {
                    StatusSelector(
                        current = job.status,
                        enabled = !isSaving && !terminal,
                        onChange = onChangeStatus,
                    )
                }
            }
        }

        // Notas
        if (isEngineer && canWriteStatus) SoluxStaggered(index = 4, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SoluxTextField(
                    value = notesDraft,
                    onValueChange = onNotesChange,
                    label = "Notas / criterios",
                    singleLine = false,
                    minLines = 3,
                    enabled = !isSaving && !terminal,
                )
                SoluxMessageBanner(error = errorMessage, success = successMessage)
                SoluxSubmitButton(
                    text = "Guardar notas",
                    onClick = onSaveNotes,
                    enabled = !isSaving && !terminal,
                    isLoading = isSaving,
                    leadingIcon = Icons.Filled.Save,
                )
            }
        }

        // Paneles (sin cambios de lógica)
        if (canEditConsumables && !terminal) {
            SoluxStaggered(index = 6, modifier = Modifier.fillMaxWidth()) {
                JobMaterialsPanel(reservationId = job.id)
            }
        }

        if (isEngineer) SoluxStaggered(index = 7, modifier = Modifier.fillMaxWidth()) {
            JobCloseoutPanel(
                reservationId = job.id,
                status = job.status,
                onClosed = onJobMutated,
            )
        }

        if (isEngineer) SoluxStaggered(index = 8, modifier = Modifier.fillMaxWidth()) {
            JobCancelPanel(
                reservationId = job.id,
                status = job.status,
                onCancelled = onJobMutated,
            )
        }
    }
}
}

/* ───────────────────────── Estado del trabajo ───────────────────────── */

@Immutable
internal data class StatusTone(val container: Color, val content: Color)

/** Color por estado con tus tokens. También sirve para el punto de estado de la lista. */
@Composable
internal fun ReservationStatus.statusTone(): StatusTone {
    val s = MaterialTheme.colorScheme
    return when (this) {
        ReservationStatus.PENDING -> StatusTone(s.secondaryContainer, s.onSecondaryContainer)
        ReservationStatus.CONFIRMED -> StatusTone(s.tertiaryContainer, s.onTertiaryContainer)
        ReservationStatus.IN_PROGRESS -> StatusTone(s.primaryContainer, s.onPrimaryContainer)
        ReservationStatus.COMPLETED -> StatusTone(s.primary, s.onPrimary)
        ReservationStatus.CANCELLED -> StatusTone(s.errorContainer, s.onErrorContainer)
        else -> StatusTone(s.surfaceVariant, s.onSurfaceVariant)
    }
}

@Composable
private fun StatusBadge(status: ReservationStatus) {
    val tone = status.statusTone()
    val container by animateColorAsState(tone.container, spring(stiffness = Spring.StiffnessLow), label = "badge-bg")
    val content by animateColorAsState(tone.content, spring(stiffness = Spring.StiffnessLow), label = "badge-fg")

    Surface(shape = CircleShape, color = container) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .background(content, CircleShape),
            )
            AnimatedContent(
                targetState = status.labelEs(),
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
                label = "badge-label",
            ) { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                )
            }
        }
    }
}

@Composable
private fun StatusSelector(
    current: ReservationStatus,
    enabled: Boolean,
    onChange: (ReservationStatus) -> Unit,
) {
    val editable = listOf(
        ReservationStatus.PENDING,
        ReservationStatus.CONFIRMED,
        ReservationStatus.IN_PROGRESS,
    )
    // Si el trabajo ya está en un estado final se muestra como chip fijo (deshabilitado).
    val choices = if (current == ReservationStatus.COMPLETED || current == ReservationStatus.CANCELLED) {
        editable + current
    } else {
        editable
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { status ->
            val tone = status.statusTone()
            SoluxChoiceChip(
                label = status.labelEs(),
                selected = current == status,
                onClick = { onChange(status) },
                enabled = enabled,
                selectedContainer = tone.container,
                selectedContent = tone.content,
            )
        }
    }
}

/* ───────────────────────── Filas de información ───────────────────────── */

private data class InfoItem(val icon: ImageVector, val label: String, val value: String)

@Composable
private fun InfoRow(item: InfoItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = item.value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/* ───────────────────────── Carga y no encontrado ───────────────────────── */

@Composable
private fun DetailSkeleton(onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shimmer = rememberSoluxShimmer()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            ),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar detalle")
        }

        SoluxStaggered(index = 0, modifier = Modifier.fillMaxWidth()) {
            SoluxSkeletonBar(shimmer, Modifier.fillMaxWidth().height(110.dp), radius = 28.dp)
        }
        SoluxStaggered(index = 1, modifier = Modifier.fillMaxWidth()) {
            SoluxSkeletonBar(shimmer, Modifier.fillMaxWidth().height(260.dp), radius = 24.dp)
        }
        SoluxStaggered(index = 2, modifier = Modifier.fillMaxWidth()) {
            SoluxSkeletonBar(shimmer, Modifier.fillMaxWidth(0.6f).height(40.dp), radius = 20.dp)
        }
    }
}

@Composable
private fun NotFoundState(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SoluxHeroIcon(
            icon = Icons.Filled.SearchOff,
            container = MaterialTheme.colorScheme.errorContainer,
            tint = MaterialTheme.colorScheme.onErrorContainer,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        SoluxPillButton(
            text = "Reintentar",
            onClick = onRetry,
            leadingIcon = Icons.Filled.Refresh,
        )
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onBack) { Text("Volver") }
    }
}