@file:OptIn(
    androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi::class
)

package com.danielitocode.facturador.infrastructure.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.danielitocode.facturador.features.auth.domain.usecases.HasFeatureUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.ObservePermissionRevisionUseCase
import com.danielitocode.facturador.features.catalog.ui.screen.CatalogEditorRoute
import com.danielitocode.facturador.features.catalog.ui.screen.CatalogListRoute
import com.danielitocode.facturador.features.consumables.ConsumablesRoute
import com.danielitocode.facturador.features.finance.ui.screen.ChargeDetailRoute
import com.danielitocode.facturador.features.finance.ui.screen.FinanceListRoute
import com.danielitocode.facturador.features.finance.ui.screen.InvoiceHistoryRoute
import com.danielitocode.facturador.features.projects.ui.screen.ProjectEditorRoute
import com.danielitocode.facturador.features.projects.ui.screen.ProjectsListRoute
import com.danielitocode.facturador.features.reservations.ui.screen.JobDetailRoute
import com.danielitocode.facturador.features.reservations.ui.screen.JobsListRoute
import com.danielitocode.facturador.features.reservations.ui.screen.CreateReservationRoute
import com.danielitocode.facturador.infrastructure.ui.network.ConnectivityBanner
import com.danielitocode.facturador.infrastructure.ui.sync.PendingSyncBanner
import org.koin.compose.koinInject

/** Bundle solo acepta tipos primitivos: persistimos el tab como String. */
private val TopLevelSaver = Saver<AppDestination.TopLevel, String>(
    save = { top ->
        when (top) {
            AppDestination.TopLevel.Jobs -> "jobs"
            AppDestination.TopLevel.Finance -> "finance"
            AppDestination.TopLevel.Projects -> "projects"
            AppDestination.TopLevel.Catalog -> "catalog"
            AppDestination.TopLevel.Consumables -> "consumables"
            AppDestination.TopLevel.Account -> "account"
        }
    },
    restore = { key ->
        when (key) {
            "finance" -> AppDestination.TopLevel.Finance
            "projects" -> AppDestination.TopLevel.Projects
            "catalog" -> AppDestination.TopLevel.Catalog
            "consumables" -> AppDestination.TopLevel.Consumables
            "account" -> AppDestination.TopLevel.Account
            else -> AppDestination.TopLevel.Jobs
        }
    }
)

@Composable
fun AppNavShell(
    userDisplayName: String,
    currentUserId: String,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    hasFeature: HasFeatureUseCase = koinInject(),
    observePermissionRevision: ObservePermissionRevisionUseCase = koinInject()
) {
    val permissionRevision by observePermissionRevision()
        .collectAsStateWithLifecycle(initialValue = 0L)

    val allowedTopLevels = remember(permissionRevision, hasFeature) {
        hasFeature.allowedTopLevels()
    }

    var selectedTopLevel by rememberSaveable(stateSaver = TopLevelSaver) {
        mutableStateOf(
            allowedTopLevels.firstOrNull { it != AppDestination.TopLevel.Account }
                ?: allowedTopLevels.firstOrNull()
                ?: AppDestination.TopLevel.Account
        )
    }

    LaunchedEffect(allowedTopLevels) {
        if (selectedTopLevel !in allowedTopLevels) {
            selectedTopLevel = allowedTopLevels.firstOrNull {
                it != AppDestination.TopLevel.Account
            } ?: allowedTopLevels.firstOrNull() ?: AppDestination.TopLevel.Account
        }
    }

    val jobsBackStack = remember {
        mutableStateListOf<AppDestination>(AppDestination.TopLevel.Jobs)
    }
    val financeBackStack = remember {
        mutableStateListOf<AppDestination>(AppDestination.TopLevel.Finance)
    }
    val projectsBackStack = remember {
        mutableStateListOf<AppDestination>(AppDestination.TopLevel.Projects)
    }
    val catalogBackStack = remember {
        mutableStateListOf<AppDestination>(AppDestination.TopLevel.Catalog)
    }
    val consumablesBackStack = remember {
        mutableStateListOf<AppDestination>(AppDestination.TopLevel.Consumables)
    }

    AdaptiveScaffold(
        selected = selectedTopLevel,
        allowedDestinations = allowedTopLevels,
        onSelect = { dest ->
            if (!hasFeature.canOpen(dest)) return@AdaptiveScaffold
            selectedTopLevel = dest
            if (dest == AppDestination.TopLevel.Jobs && jobsBackStack.isEmpty()) {
                jobsBackStack.add(AppDestination.TopLevel.Jobs)
            }
            if (dest == AppDestination.TopLevel.Finance && financeBackStack.isEmpty()) {
                financeBackStack.add(AppDestination.TopLevel.Finance)
            }
            if (dest == AppDestination.TopLevel.Projects && projectsBackStack.isEmpty()) {
                projectsBackStack.add(AppDestination.TopLevel.Projects)
            }
            if (dest == AppDestination.TopLevel.Catalog && catalogBackStack.isEmpty()) {
                catalogBackStack.add(AppDestination.TopLevel.Catalog)
            }
            if (dest == AppDestination.TopLevel.Consumables && consumablesBackStack.isEmpty()) {
                consumablesBackStack.add(AppDestination.TopLevel.Consumables)
            }
        },
        modifier = modifier
    ) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
        ) {
            ConnectivityBanner()
            PendingSyncBanner()
            Box(modifier = Modifier.weight(1f)) {
                when (selectedTopLevel) {
                    AppDestination.TopLevel.Jobs -> {
                        if (hasFeature.canOpen(AppDestination.TopLevel.Jobs)) {
                            JobsNavHost(backStack = jobsBackStack, modifier = Modifier.fillMaxSize())
                        } else {
                            ForbiddenPane("Trabajos")
                        }
                    }

                    AppDestination.TopLevel.Finance -> {
                        if (hasFeature.canOpen(AppDestination.TopLevel.Finance)) {
                            FinanceNavHost(
                                backStack = financeBackStack,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            ForbiddenPane("Finanzas")
                        }
                    }

                    AppDestination.TopLevel.Projects -> {
                        if (hasFeature.canOpen(AppDestination.TopLevel.Projects)) {
                            ProjectsNavHost(
                                backStack = projectsBackStack,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            ForbiddenPane("Proyectos")
                        }
                    }

                    AppDestination.TopLevel.Catalog -> {
                        if (hasFeature.canOpen(AppDestination.TopLevel.Catalog)) {
                            CatalogNavHost(
                                backStack = catalogBackStack,
                                currentUserId = currentUserId,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            ForbiddenPane("Catálogo")
                        }
                    }

                    AppDestination.TopLevel.Consumables -> {
                        if (hasFeature.canOpen(AppDestination.TopLevel.Consumables)) {
                            ConsumablesNavHost(
                                backStack = consumablesBackStack,
                                currentUserId = currentUserId,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            ForbiddenPane("Consumibles")
                        }
                    }

                    AppDestination.TopLevel.Account -> {
                        AccountSection(displayName = userDisplayName, onLogout = onLogout)
                    }
                }
            }
        }
    }
}

@Composable
private fun ForbiddenPane(label: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            "Sin permiso de lectura para $label",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun JobsNavHost(
    backStack: SnapshotStateList<AppDestination>,
    modifier: Modifier = Modifier
) {
    val listDetailStrategy = rememberListDetailSceneStrategy<AppDestination>()
    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
        sceneStrategies = listOf(listDetailStrategy),
        entryProvider = entryProvider {
            entry<AppDestination.TopLevel.Jobs>(
                metadata = ListDetailSceneStrategy.listPane(
                    detailPlaceholder = {
                        DetailPlaceholderPane("Selecciona un trabajo para ver el detalle")
                    }
                )
            ) {
                JobsListRoute(
                    onOpenJob = { id ->
                        val last = backStack.lastOrNull()
                        if (last is AppDestination.JobDetail) backStack.removeAt(backStack.lastIndex)
                        backStack.add(AppDestination.JobDetail(id))
                    },
                    onCreateReservation = {
                        if (backStack.lastOrNull() != AppDestination.ReservationCreate) {
                            backStack.add(AppDestination.ReservationCreate)
                        }
                    }
                )
            }
            entry<AppDestination.ReservationCreate>(
                metadata = ListDetailSceneStrategy.detailPane()
            ) {
                CreateReservationRoute(
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    onCreated = { id ->
                        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                        backStack.add(AppDestination.JobDetail(id))
                    }
                )
            }
            entry<AppDestination.JobDetail>(
                metadata = ListDetailSceneStrategy.detailPane()
            ) { key ->
                JobDetailRoute(
                    jobId = key.id,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
                )
            }
        }
    )
}

@Composable
private fun FinanceNavHost(
    backStack: SnapshotStateList<AppDestination>,
    modifier: Modifier = Modifier
) {
    val listDetailStrategy = rememberListDetailSceneStrategy<AppDestination>()
    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
        sceneStrategies = listOf(listDetailStrategy),
        entryProvider = entryProvider {
            entry<AppDestination.TopLevel.Finance>(
                metadata = ListDetailSceneStrategy.listPane(
                    detailPlaceholder = {
                        DetailPlaceholderPane("Selecciona un cargo para registrar cobros")
                    }
                )
            ) {
                FinanceListRoute(
                    onOpenInvoices = {
                        if (backStack.lastOrNull() != AppDestination.InvoiceHistory) {
                            backStack.add(AppDestination.InvoiceHistory)
                        }
                    },
                    onOpenCharge = { id ->
                        val last = backStack.lastOrNull()
                        if (last is AppDestination.ChargeDetail) backStack.removeAt(backStack.lastIndex)
                        backStack.add(AppDestination.ChargeDetail(id))
                    }
                )
            }
            entry<AppDestination.InvoiceHistory> { 
                InvoiceHistoryRoute(
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
                )
            }
            entry<AppDestination.ChargeDetail>(
                metadata = ListDetailSceneStrategy.detailPane()
            ) { key ->
                ChargeDetailRoute(
                    chargeId = key.id,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
                )
            }
        }
    )
}

@Composable
private fun ProjectsNavHost(
    backStack: SnapshotStateList<AppDestination>,
    modifier: Modifier = Modifier
) {
    val listDetailStrategy = rememberListDetailSceneStrategy<AppDestination>()
    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
        sceneStrategies = listOf(listDetailStrategy),
        entryProvider = entryProvider {
            entry<AppDestination.TopLevel.Projects>(
                metadata = ListDetailSceneStrategy.listPane(
                    detailPlaceholder = {
                        DetailPlaceholderPane("Selecciona un proyecto o crea uno nuevo")
                    }
                )
            ) {
                ProjectsListRoute(
                    onOpenProject = { id ->
                        val last = backStack.lastOrNull()
                        if (last is AppDestination.ProjectEditor) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                        backStack.add(AppDestination.ProjectEditor(id))
                    },
                    onCreate = {
                        val last = backStack.lastOrNull()
                        if (last is AppDestination.ProjectEditor) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                        backStack.add(AppDestination.ProjectEditor(null))
                    }
                )
            }
            entry<AppDestination.ProjectEditor>(
                metadata = ListDetailSceneStrategy.detailPane()
            ) { key ->
                val popToList = {
                    while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                }
                ProjectEditorRoute(
                    projectId = key.id,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    onSaved = popToList,
                    onDeleted = popToList
                )
            }
        }
    )
}

@Composable
private fun CatalogNavHost(
    backStack: SnapshotStateList<AppDestination>,
    currentUserId: String,
    modifier: Modifier = Modifier
) {
    val listDetailStrategy = rememberListDetailSceneStrategy<AppDestination>()
    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
        sceneStrategies = listOf(listDetailStrategy),
        entryProvider = entryProvider {
            entry<AppDestination.TopLevel.Catalog>(
                metadata = ListDetailSceneStrategy.listPane(
                    detailPlaceholder = {
                        DetailPlaceholderPane("Selecciona un ítem o crea uno nuevo")
                    }
                )
            ) {
                CatalogListRoute(
                    onOpenItem = { id ->
                        val last = backStack.lastOrNull()
                        if (last is AppDestination.CatalogItemEditor) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                        backStack.add(AppDestination.CatalogItemEditor(id))
                    },
                    onCreate = {
                        val last = backStack.lastOrNull()
                        if (last is AppDestination.CatalogItemEditor) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                        backStack.add(AppDestination.CatalogItemEditor(null))
                    },
                )
            }
            entry<AppDestination.CatalogItemEditor>(
                metadata = ListDetailSceneStrategy.detailPane()
            ) { key ->
                CatalogEditorRoute(
                    itemId = key.id,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    onSaved = {
                        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    }
                )
            }
        }
    )
}

@Composable
private fun ConsumablesNavHost(
    backStack: SnapshotStateList<AppDestination>,
    currentUserId: String,
    modifier: Modifier = Modifier
) {
    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = {},
        entryProvider = entryProvider {
            entry<AppDestination.TopLevel.Consumables> {
                ConsumablesRoute(currentUserId = currentUserId)
            }
        }
    )
}

@Composable
private fun DetailPlaceholderPane(message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AccountSection(
    displayName: String,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    AdaptiveContent(modifier = modifier.fillMaxSize()) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp).padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Cuenta operativa", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(24.dp))
            Text(displayName, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onLogout, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cerrar sesión") }
        }
    }
    }
}
