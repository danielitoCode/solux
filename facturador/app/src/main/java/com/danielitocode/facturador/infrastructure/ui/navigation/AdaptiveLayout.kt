package com.danielitocode.facturador.infrastructure.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowWidthSizeClass

/**
 * Scaffold raíz de la aplicación. En compacto integra navegación inferior;
 * en ventanas medianas y expandidas integra NavigationRail lateral.
 */
@Composable
fun AdaptiveScaffold(
    selected: AppDestination.TopLevel,
    onSelect: (AppDestination.TopLevel) -> Unit,
    allowedDestinations: List<AppDestination.TopLevel> = TopLevelDestinations,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val widthClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val useRail = widthClass != WindowWidthSizeClass.COMPACT
    val items = remember(allowedDestinations) {
        TopLevelNavItems.filter { it.destination in allowedDestinations }
    }
    val navigationColor = MaterialTheme.colorScheme.surfaceContainer

    if (useRail) {
        Row(modifier = modifier.fillMaxSize()) {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                containerColor = navigationColor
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
                            icon = { androidx.compose.material3.Icon(item.icon, item.label) },
                            label = { Text(item.label) }
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                containerColor = MaterialTheme.colorScheme.background,
                content = content
            )
        }
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = navigationColor) {
                    items.forEach { item ->
                        NavigationBarItem(
                            selected = item.destination == selected,
                            onClick = { onSelect(item.destination) },
                            icon = { androidx.compose.material3.Icon(item.icon, item.label) },
                            label = if (item.destination == selected) {
                                { Text(item.label) }
                            } else {
                                null
                            },
                            alwaysShowLabel = false
                        )
                    }
                }
            },
            content = content
        )
    }
}

/**
 * Contenedor de lectura/listado: centra el contenido y limita su ancho
 * según el espacio disponible, sin reservar insets globales artificiales.
 */
@Composable
fun AdaptiveContent(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val widthClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val maxContentWidth = when (widthClass) {
        WindowWidthSizeClass.COMPACT -> 720.dp
        WindowWidthSizeClass.MEDIUM -> 1120.dp
        else -> 1600.dp
    }
    val horizontalPadding = when (widthClass) {
        WindowWidthSizeClass.COMPACT -> 12.dp
        WindowWidthSizeClass.MEDIUM -> 16.dp
        else -> 20.dp
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = maxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
        ) {
            content()
        }
    }
}

/**
 * Contenedor común para formularios. Mantiene ancho legible en pantallas
 * grandes y padding proporcional, sin imponer scroll ni altura.
 */
@Composable
fun AdaptiveFormLayout(
    modifier: Modifier = Modifier,
    verticalSpacing: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable () -> Unit
) {
    val widthClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val horizontalPadding = when (widthClass) {
        WindowWidthSizeClass.COMPACT -> 16.dp
        WindowWidthSizeClass.MEDIUM -> 24.dp
        else -> 32.dp
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing)
        ) {
            content()
        }
    }
}
