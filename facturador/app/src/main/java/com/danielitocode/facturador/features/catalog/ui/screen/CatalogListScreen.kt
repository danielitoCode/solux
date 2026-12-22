package com.danielitocode.facturador.features.catalog.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItem
import com.danielitocode.facturador.features.catalog.ui.viewmodel.CatalogListViewModel
import com.danielitocode.facturador.ui.foundation.SoluxBackdrop
import com.danielitocode.facturador.ui.foundation.SoluxChoiceChip
import com.danielitocode.facturador.ui.foundation.SoluxEmptyState
import com.danielitocode.facturador.ui.foundation.SoluxErrorState
import com.danielitocode.facturador.ui.foundation.SoluxNavigableCard
import com.danielitocode.facturador.ui.foundation.SoluxSpinningRefresh
import com.danielitocode.facturador.ui.foundation.SoluxStaggered
import com.danielitocode.facturador.ui.foundation.SoluxStatusDot
import com.danielitocode.facturador.ui.theme.SoluxTheme
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import java.text.NumberFormat
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun CatalogListRoute(
    onOpenItem: (String) -> Unit,
    onCreate: () -> Unit,
    onOpenConsumables: () -> Unit,
    viewModel: CatalogListViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CatalogListScreen(
        isLoading = state.isLoading,
        items = state.visible,
        activeOnly = state.activeOnly,
        errorMessage = state.errorMessage,
        onRefresh = viewModel::refresh,
        onToggleActiveOnly = viewModel::toggleActiveOnly,
        onToggleItemActive = viewModel::toggleItemActive,
        onOpenItem = onOpenItem,
        onCreate = onCreate,
        onOpenConsumables = onOpenConsumables
    )
}

private enum class CatalogScreenState { Loading, Error, Empty, Content }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogListScreen(
    isLoading: Boolean,
    items: List<CatalogItem>,
    activeOnly: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onToggleActiveOnly: () -> Unit,
    onToggleItemActive: (String, Boolean) -> Unit,
    onOpenItem: (String) -> Unit,
    onCreate: () -> Unit,
    onOpenConsumables: () -> Unit,
    modifier: Modifier = Modifier
) {
    val money = remember { NumberFormat.getCurrencyInstance(Locale("es", "US")) }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val screenState = when {
        isLoading -> CatalogScreenState.Loading
        errorMessage != null && items.isEmpty() -> CatalogScreenState.Error
        items.isEmpty() -> CatalogScreenState.Empty
        else -> CatalogScreenState.Content
    }

    Box(modifier.fillMaxSize()) {
        SoluxBackdrop()

        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
            ) {
                TopAppBar(
                    title = {
                        Text(
                            "Catálogo",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    actions = {
                        TextButton(onClick = onOpenConsumables) { Text("Consumibles") }
                        SoluxSpinningRefresh(
                            spinning = isLoading,
                            onClick = onRefresh,
                            enabled = !isLoading,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    ),
                    scrollBehavior = scrollBehavior,
                )

                SoluxChoiceChip(
                    label = if (activeOnly) "Solo activos" else "Todos",
                    selected = activeOnly,
                    onClick = onToggleActiveOnly,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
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
                    label = "catalog-state",
                ) { target ->
                    when (target) {
                        CatalogScreenState.Loading -> Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Cargando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        CatalogScreenState.Error -> SoluxErrorState(
                            message = errorMessage.orEmpty(),
                            onRetry = onRefresh,
                        )

                        CatalogScreenState.Empty -> SoluxEmptyState(
                            title = "Catálogo vacío",
                            icon = Icons.Filled.Inventory2,
                        )

                        CatalogScreenState.Content -> CatalogContent(
                            items = items,
                            money = money,
                            onOpenItem = onOpenItem,
                            onToggleItemActive = onToggleItemActive,
                        )
                    }
                }
            }

            FloatingActionButton(
                onClick = onCreate,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = CircleShape,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Nuevo ítem")
            }
        }
    }
}

@Composable
private fun CatalogContent(
    items: List<CatalogItem>,
    money: NumberFormat,
    onOpenItem: (String) -> Unit,
    onToggleItemActive: (String, Boolean) -> Unit,
) {
    var introDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1000.milliseconds)
        introDone = true
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 88.dp + navBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            SoluxStaggered(
                index = index.coerceAtMost(8),
                enabled = !introDone,
                modifier = Modifier.fillMaxWidth(),
            ) {
                CatalogListItem(
                    item = item,
                    money = money,
                    onClick = { onOpenItem(item.id) },
                    onActiveChange = { onToggleItemActive(item.id, it) },
                )
            }
        }
    }
}

@Composable
private fun CatalogListItem(
    item: CatalogItem,
    money: NumberFormat,
    onClick: () -> Unit,
    onActiveChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    SoluxNavigableCard(onClick = onClick, showChevron = true) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                SoluxStatusDot(
                    label = if (item.isActive) "Activo" else "Inactivo",
                    color = if (item.isActive) SoluxTheme.extra.leaf else scheme.outline,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                listOfNotNull(
                    item.category.labelEs,
                    item.provider,
                    item.scope.labelEs,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    item.price?.let { money.format(it) } ?: "Sin precio",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                )
                Switch(checked = item.isActive, onCheckedChange = onActiveChange)
            }
        }
    }
}
