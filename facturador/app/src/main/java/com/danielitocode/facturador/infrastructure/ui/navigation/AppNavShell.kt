package com.danielitocode.facturador.infrastructure.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay

/**
 * Shell post-login:
 * - Chrome adaptive (bar vs rail) según ancho de ventana
 * - Nav3 [NavDisplay] + [ListDetailSceneStrategy] para Trabajos (list/detail)
 * - Resto de tabs como single-pane placeholders listos para features
 */
@Composable
fun AppNavShell(
    userDisplayName: String,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTopLevel by rememberSaveable {
        mutableStateOf<AppDestination.TopLevel>(AppDestination.TopLevel.Jobs)
    }

    // Back stack por tab (simple; Jobs soporta list + detail)
    val jobsBackStack = remember {
        mutableStateListOf<AppDestination>(AppDestination.TopLevel.Jobs)
    }

    AdaptiveNavigationChrome(
        selected = selectedTopLevel,
        onSelect = { dest ->
            selectedTopLevel = dest
            if (dest == AppDestination.TopLevel.Jobs && jobsBackStack.isEmpty()) {
                jobsBackStack.add(AppDestination.TopLevel.Jobs)
            }
        },
        modifier = modifier
    ) {
        when (selectedTopLevel) {
            AppDestination.TopLevel.Jobs -> {
                JobsNavHost(
                    backStack = jobsBackStack,
                    modifier = Modifier.fillMaxSize()
                )
            }

            AppDestination.TopLevel.Finance -> {
                SectionPlaceholder(
                    title = "Finanzas",
                    subtitle = "Facturación y liquidación operativa"
                )
            }

            AppDestination.TopLevel.Projects -> {
                SectionPlaceholder(
                    title = "Proyectos",
                    subtitle = "Alta de proyectos terminados"
                )
            }

            AppDestination.TopLevel.Catalog -> {
                SectionPlaceholder(
                    title = "Catálogo",
                    subtitle = "Productos, equipos y herramientas"
                )
            }

            AppDestination.TopLevel.Account -> {
                AccountSection(
                    displayName = userDisplayName,
                    onLogout = onLogout
                )
            }
        }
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
        onBack = {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
        },
        sceneStrategy = listDetailStrategy,
        entryProvider = entryProvider {
            entry<AppDestination.TopLevel.Jobs>(
                metadata = ListDetailSceneStrategy.listPane(
                    detailPlaceholder = {
                        DetailPlaceholderPane(
                            message = "Selecciona un trabajo para ver el detalle"
                        )
                    }
                )
            ) {
                JobsListPane(
                    onOpenJob = { id ->
                        // Evita duplicar el mismo detail encima
                        val existing = backStack.indexOfFirst {
                            it is AppDestination.JobDetail && it.id == id
                        }
                        if (existing >= 0) {
                            // ya está; no apilar de más
                        } else {
                            // un solo detail activo: reemplaza detail previo
                            val last = backStack.lastOrNull()
                            if (last is AppDestination.JobDetail) {
                                backStack.removeAt(backStack.lastIndex)
                            }
                            backStack.add(AppDestination.JobDetail(id))
                        }
                    }
                )
            }

            entry<AppDestination.JobDetail>(
                metadata = ListDetailSceneStrategy.detailPane()
            ) { key ->
                JobDetailPane(
                    jobId = key.id,
                    onBack = {
                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                    }
                )
            }
        }
    )
}

@Composable
private fun JobsListPane(
    onOpenJob: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Trabajos entrantes", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Lista operativa (placeholder). Toca un ítem para abrir detail adaptive.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        listOf("SLX-DEMO0001", "SLX-DEMO0002", "SLX-DEMO0003").forEach { code ->
            TextButton(onClick = { onOpenJob(code) }) {
                Text(code)
            }
        }
    }
}

@Composable
private fun JobDetailPane(
    jobId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Detalle de trabajo", style = MaterialTheme.typography.headlineSmall)
        Text(
            jobId,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            "Aquí irá materials, criterios y closeout (feature reservations).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = onBack) {
            Text("Cerrar detalle")
        }
    }
}

@Composable
private fun DetailPlaceholderPane(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionPlaceholder(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AccountSection(
    displayName: String,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(modifier = modifier.fillMaxSize()) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Cuenta operativa", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onLogout) {
                Text("Cerrar sesión")
            }
        }
    }
}
