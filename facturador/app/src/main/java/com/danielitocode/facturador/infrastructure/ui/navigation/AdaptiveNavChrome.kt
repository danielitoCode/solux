package com.danielitocode.facturador.infrastructure.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowWidthSizeClass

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

@Composable
fun rememberUseNavigationRail(): Boolean {
    val widthClass = currentWindowAdaptiveInfo()
        .windowSizeClass
        .windowWidthSizeClass
    return widthClass != WindowWidthSizeClass.COMPACT
}

@Composable
fun AdaptiveNavigationChrome(
    selected: AppDestination.TopLevel,
    onSelect: (AppDestination.TopLevel) -> Unit,
    allowedDestinations: List<AppDestination.TopLevel> = TopLevelDestinations,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val useRail = rememberUseNavigationRail()
    val items = remember(allowedDestinations) {
        TopLevelNavItems.filter { it.destination in allowedDestinations }
    }
    // Superficie semitransparente para que el SolarBackdrop se perciba detrás
    val chromeColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)

    if (useRail) {
        Row(modifier = modifier.fillMaxSize()) {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                containerColor = chromeColor
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items.forEach { item ->
                        NavigationRailItem(
                            selected = item.destination == selected,
                            onClick = { onSelect(item.destination) },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) }
                        )
                    }
                }
            }
            content()
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            Row(modifier = Modifier.weight(1f)) {
                content()
            }
            NavigationBar(containerColor = chromeColor) {
                items.forEach { item ->
                    NavigationBarItem(
                        selected = item.destination == selected,
                        onClick = { onSelect(item.destination) },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    }
}

fun AppDestination.TopLevel.title(): String = when (this) {
    AppDestination.TopLevel.Jobs -> "Trabajos"
    AppDestination.TopLevel.Finance -> "Finanzas"
    AppDestination.TopLevel.Projects -> "Proyectos"
    AppDestination.TopLevel.Catalog -> "Catálogo"
    AppDestination.TopLevel.Consumables -> "Consumibles"
    AppDestination.TopLevel.Account -> "Cuenta"
}
