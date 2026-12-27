package com.danielitocode.facturador.infrastructure.ui.network

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.infrastructure.network.NetworkMonitor
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/**
 * Indicador de conectividad:
 * - Offline: banner persistente (errorContainer).
 * - Al recuperar red: aviso breve de "conexión restablecida".
 */
@Composable
fun ConnectivityBanner(
    modifier: Modifier = Modifier,
    networkMonitor: NetworkMonitor = koinInject()
) {
    val online by networkMonitor.onlineFlow()
        .collectAsStateWithLifecycle(initialValue = networkMonitor.isOnline())

    var showRestored by remember { mutableStateOf(false) }
    var hadOffline by remember { mutableStateOf(!networkMonitor.isOnline()) }

    LaunchedEffect(online) {
        if (!online) {
            hadOffline = true
            showRestored = false
        } else if (hadOffline) {
            showRestored = true
            delay(2_800)
            showRestored = false
            hadOffline = false
        }
    }

    AnimatedVisibility(
        visible = !online,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        StatusRow(
            icon = Icons.Filled.WifiOff,
            text = "Sin conexión · trabajando en modo offline",
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    }

    AnimatedVisibility(
        visible = online && showRestored,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        StatusRow(
            icon = Icons.Filled.CloudDone,
            text = "Conexión restablecida · sincronizando si hay pendientes",
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun StatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(containerColor)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = contentColor)
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor
        )
    }
}
