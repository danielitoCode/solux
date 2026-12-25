package com.danielitocode.facturador.infrastructure.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Payments
import androidx.compose.ui.graphics.vector.ImageVector

data class TopLevelNavItem(
    val destination: AppDestination.TopLevel,
    val label: String,
    val icon: ImageVector
)

val TopLevelNavItems: List<TopLevelNavItem> = listOf(
    TopLevelNavItem(AppDestination.TopLevel.Jobs, "Trabajos", Icons.AutoMirrored.Filled.ListAlt),
    TopLevelNavItem(AppDestination.TopLevel.Finance, "Finanzas", Icons.Filled.Payments),
    TopLevelNavItem(AppDestination.TopLevel.Projects, "Proyectos", Icons.Filled.Folder),
    TopLevelNavItem(AppDestination.TopLevel.Catalog, "Catálogo", Icons.Filled.Inventory2),
    TopLevelNavItem(AppDestination.TopLevel.Consumables, "Consumibles", Icons.Filled.Inventory2),
    TopLevelNavItem(AppDestination.TopLevel.Account, "Cuenta", Icons.Filled.AccountCircle)
)

fun AppDestination.TopLevel.title(): String = when (this) {
    AppDestination.TopLevel.Jobs -> "Trabajos"
    AppDestination.TopLevel.Finance -> "Finanzas"
    AppDestination.TopLevel.Projects -> "Proyectos"
    AppDestination.TopLevel.Catalog -> "Catálogo"
    AppDestination.TopLevel.Consumables -> "Consumibles"
    AppDestination.TopLevel.Account -> "Cuenta"
}
