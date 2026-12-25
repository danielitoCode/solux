package com.danielitocode.facturador.features.reservations.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.ui.model.labelEs
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobsListViewModel
import com.danielitocode.facturador.ui.foundation.SoluxBackdrop
import com.danielitocode.facturador.ui.foundation.SoluxPillButton
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.theme.SoluxTheme
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.ceil
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun JobsListRoute(
    onOpenJob: (String) -> Unit,
    onCreateReservation: () -> Unit,
    viewModel: JobsListViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    JobsListScreen(
        isLoading = state.isLoading,
        isRefreshing = state.isRefreshing,
        items = state.items,
        errorMessage = state.errorMessage,
        canCreateReservation = state.canCreateReservation,
        onRefresh = viewModel::refresh,
        onOpenJob = onOpenJob,
        onCreateReservation = onCreateReservation
    )
}

private enum class JobsScreenState { Loading, Error, Empty, Content }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobsListScreen(
    isLoading: Boolean,
    isRefreshing: Boolean,
    items: List<Reservation>,
    errorMessage: String?,
    canCreateReservation: Boolean,
    onRefresh: () -> Unit,
    onOpenJob: (String) -> Unit,
    onCreateReservation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val screenState = when {
        isLoading -> JobsScreenState.Loading
        errorMessage != null && items.isEmpty() -> JobsScreenState.Error
        items.isEmpty() -> JobsScreenState.Empty
        else -> JobsScreenState.Content
    }

    Box(modifier.fillMaxSize()) {
        SoluxBackdrop()

        Column(
            Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        ) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Trabajos entrantes",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        AnimatedVisibility(
                            visible = screenState == JobsScreenState.Content,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            PendingCount(count = items.size)
                        }
                    }
                },
                actions = {
                    if (canCreateReservation) {
                        TextButton(onClick = onCreateReservation) {
                            Text("Nueva reserva")
                        }
                    }
                    RefreshButton(
                        isRefreshing = isRefreshing,
                        enabled = !isLoading && !isRefreshing,
                        onClick = onRefresh,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                ),
                scrollBehavior = scrollBehavior,
            )

            AnimatedContent(
                targetState = screenState,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 60)) +
                            scaleIn(
                                initialScale = 0.96f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessLow,
                                ),
                            )) togetherWith fadeOut(tween(120))
                },
                modifier = Modifier.fillMaxSize(),
                label = "jobs-state",
            ) { target ->
                when (target) {
                    JobsScreenState.Loading -> JobsSkeleton()

                    JobsScreenState.Error -> ErrorState(
                        message = errorMessage.orEmpty(),
                        onRetry = onRefresh,
                    )

                    JobsScreenState.Empty -> EmptyState()

                    JobsScreenState.Content -> JobsContent(
                        items = items,
                        errorMessage = errorMessage,
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        onOpenJob = onOpenJob,
                    )
                }
            }
        }
    }
}

/* ───────────────────────── Cabecera ───────────────────────── */

@Composable
private fun PendingCount(count: Int) {
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            (slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn()) togetherWith
                    (slideOutVertically { -it } + fadeOut())
        },
        label = "pending-count",
    ) { n ->
        Text(
            text = if (n == 1) "1 pendiente" else "$n pendientes",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Botón de refresco: gira mientras carga y se asienta con un pequeño rebote al terminar. */
@Composable
private fun RefreshButton(
    isRefreshing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            while (true) {
                rotation.animateTo(rotation.value + 360f, tween(900, easing = LinearEasing))
            }
        } else {
            val settle = ceil(rotation.value / 360f) * 360f
            rotation.animateTo(
                targetValue = settle,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow),
            )
            rotation.snapTo(0f)
        }
    }

    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.padding(end = 8.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = "Actualizar",
            modifier = Modifier.graphicsLayer { rotationZ = rotation.value },
        )
    }
}

/* ───────────────────────── Contenido ───────────────────────── */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JobsContent(
    items: List<Reservation>,
    errorMessage: String?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenJob: (String) -> Unit,
) {
    // La entrada escalonada solo ocurre en la carga inicial; luego los ítems aparecen normal al hacer scroll.
    var introDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1000.milliseconds)
        introDone = true
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.fillMaxSize()) {
            InlineError(message = errorMessage, onRetry = onRefresh)

            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 24.dp + navBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(items, key = { _, job -> job.id }) { index, job ->
                    SoluxStaggered(
                        index = index.coerceAtMost(8),
                        enabled = !introDone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                    ) {
                        JobListItem(job = job, onClick = { onOpenJob(job.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun JobListItem(
    job: Reservation,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "card-press",
    )
    val nudge by animateDpAsState(
        targetValue = if (pressed) 6.dp else 0.dp,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "chevron-nudge",
    )

    val details = listOfNotNull(
        job.serviceCategory.takeIf { it.isNotBlank() },
        job.preferredDate.takeIf { it.isNotBlank() },
        job.preferredTimeSlot.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    val detailsText = details.ifBlank { job.address }
    val detailsIcon = if (details.isBlank()) Icons.Filled.LocationOn else Icons.Filled.Schedule

    Card(
        onClick = onClick,
        interactionSource = interaction,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp, pressedElevation = 6.dp),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = CircleShape, color = scheme.primaryContainer) {
                        Text(
                            text = job.trackingCode,
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onPrimaryContainer,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    StatusChip(label = job.status.labelEs())
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = job.customerName,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = detailsIcon,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = detailsText,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = scheme.outline,
                modifier = Modifier
                    .offset(x = nudge)
                    .size(28.dp),
            )
        }
    }
}

@Composable
private fun StatusChip(label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(SoluxTheme.extra.sun, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Banner de error cuando ya hay datos en pantalla (la lista sigue usable). */
@Composable
private fun InlineError(message: String?, onRetry: () -> Unit) {
    var last by remember { mutableStateOf("") }
    if (message != null) last = message

    AnimatedVisibility(
        visible = message != null,
        enter = expandVertically(
            animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
        ) + fadeIn(),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = last,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text("Reintentar", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

/* ───────────────────────── Estados vacíos y error ───────────────────────── */

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HeroIcon(
            icon = Icons.Filled.TaskAlt,
            container = MaterialTheme.colorScheme.primaryContainer,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "No hay trabajos pendientes",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HeroIcon(
            icon = Icons.Filled.CloudOff,
            container = MaterialTheme.colorScheme.errorContainer,
            tint = MaterialTheme.colorScheme.onErrorContainer,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        SoluxPillButton(
            text = "Reintentar",
            onClick = onRetry,
            leadingIcon = Icons.Filled.Refresh,
        )
    }
}

/** Icono grande que entra con pop elástico y luego "flota" suavemente. */
@Composable
private fun HeroIcon(
    icon: ImageVector,
    container: Color,
    tint: Color,
) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
    }
    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bob-y",
    )

    Box(
        modifier = Modifier
            .size(96.dp)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                translationY = bob.dp.toPx()
            }
            .background(container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(44.dp),
        )
    }
}

/* ───────────────────────── Skeleton de carga ───────────────────────── */

@Composable
private fun JobsSkeleton() {
    val scheme = MaterialTheme.colorScheme
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -400f,
        targetValue = 1400f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "shimmer-x",
    )
    val shimmer = Brush.linearGradient(
        colors = listOf(scheme.surfaceContainerHigh, scheme.surface, scheme.surfaceContainerHigh),
        start = Offset(x, 0f),
        end = Offset(x + 400f, 200f),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(5) { index ->
            SoluxStaggered(index = index, modifier = Modifier.fillMaxWidth()) {
                SkeletonCard(shimmer)
            }
        }
    }
}

@Composable
private fun SkeletonCard(shimmer: Brush) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainer,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonBar(shimmer, Modifier.width(96.dp).height(26.dp), radius = 13.dp)
                SkeletonBar(shimmer, Modifier.width(64.dp).height(14.dp))
            }
            Spacer(Modifier.height(14.dp))
            SkeletonBar(shimmer, Modifier.fillMaxWidth(0.6f).height(18.dp))
            Spacer(Modifier.height(10.dp))
            SkeletonBar(shimmer, Modifier.fillMaxWidth(0.4f).height(12.dp))
        }
    }
}

@Composable
private fun SkeletonBar(
    shimmer: Brush,
    modifier: Modifier,
    radius: androidx.compose.ui.unit.Dp = 8.dp,
) {
    Box(modifier.background(shimmer, RoundedCornerShape(radius)))
}