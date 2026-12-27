package com.danielitocode.facturador.features.projects.ui.screen

import com.danielitocode.facturador.infrastructure.ui.navigation.AdaptiveContent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.danielitocode.facturador.features.projects.domain.entities.Project
import com.danielitocode.facturador.features.projects.ui.viewmodel.ProjectsListViewModel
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
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun ProjectsListRoute(
    onOpenProject: (String) -> Unit,
    onCreate: () -> Unit,
    viewModel: ProjectsListViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProjectsListScreen(
        isLoading = state.isLoading,
        items = state.visible,
        publishedOnly = state.publishedOnly,
        errorMessage = state.errorMessage,
        onRefresh = viewModel::refresh,
        onTogglePublishedOnly = viewModel::togglePublishedOnly,
        onTogglePublished = viewModel::togglePublished,
        onOpenProject = onOpenProject,
        onCreate = onCreate
    )
}

private enum class ProjectsScreenState { Loading, Error, Empty, Content }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsListScreen(
    isLoading: Boolean,
    items: List<Project>,
    publishedOnly: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onTogglePublishedOnly: () -> Unit,
    onTogglePublished: (String, Boolean) -> Unit,
    onOpenProject: (String) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val screenState = when {
        isLoading -> ProjectsScreenState.Loading
        errorMessage != null && items.isEmpty() -> ProjectsScreenState.Error
        items.isEmpty() -> ProjectsScreenState.Empty
        else -> ProjectsScreenState.Content
    }

    Box(modifier.fillMaxSize()) {
        SoluxBackdrop()

        Box(Modifier.fillMaxSize()) {
AdaptiveContent(modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
            ) {
                TopAppBar(
                    title = {
                        Text(
                            "Proyectos",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    actions = {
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
                    label = if (publishedOnly) "Publicados" else "Todos",
                    selected = publishedOnly,
                    onClick = onTogglePublishedOnly,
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
                    label = "projects-state",
                ) { target ->
                    when (target) {
                        ProjectsScreenState.Loading -> Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Cargando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        ProjectsScreenState.Error -> SoluxErrorState(
                            message = errorMessage.orEmpty(),
                            onRetry = onRefresh,
                        )

                        ProjectsScreenState.Empty -> SoluxEmptyState(
                            title = "Sin proyectos",
                            icon = Icons.Filled.Folder,
                        )

                        ProjectsScreenState.Content -> ProjectsContent(
                            items = items,
                            onOpenProject = onOpenProject,
                            onTogglePublished = onTogglePublished,
                        )
                    }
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
                Icon(Icons.Filled.Add, contentDescription = "Nuevo proyecto")
            }
        }
    }
}

@Composable
private fun ProjectsContent(
    items: List<Project>,
    onOpenProject: (String) -> Unit,
    onTogglePublished: (String, Boolean) -> Unit,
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
        itemsIndexed(items, key = { _, p -> p.id }) { index, project ->
            SoluxStaggered(
                index = index.coerceAtMost(8),
                enabled = !introDone,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ProjectListItem(
                    project = project,
                    onClick = { onOpenProject(project.id) },
                    onPublishedChange = { onTogglePublished(project.id, it) },
                )
            }
        }
    }
}

@Composable
private fun ProjectListItem(
    project: Project,
    onClick: () -> Unit,
    onPublishedChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val thumb = project.gallery.firstOrNull()

    SoluxNavigableCard(onClick = onClick) {
        if (thumb != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(thumb)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .padding(end = 0.dp),
                contentScale = ContentScale.Crop,
            )
            Spacer(modifier = Modifier.padding(end = 12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    project.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                SoluxStatusDot(
                    label = if (project.isPublished) "Web" else "Borrador",
                    color = if (project.isPublished) SoluxTheme.extra.leaf else scheme.outline,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                listOfNotNull(
                    project.location.ifBlank { null },
                    project.category.ifBlank { null },
                    project.capacityKw?.let { "$it kW" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Switch(checked = project.isPublished, onCheckedChange = onPublishedChange)
            }
        }
    }
}
