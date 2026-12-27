package com.danielitocode.facturador.infrastructure.sync

import com.danielitocode.facturador.infrastructure.network.NetworkMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Al recuperar red, dispara proceso de la cola sin intervención del usuario.
 */
class SyncBootstrap(
    private val networkMonitor: NetworkMonitor,
    private val syncScheduler: SyncScheduler,
    private val appScope: CoroutineScope
) {
    fun start() {
        appScope.launch {
            networkMonitor.onlineFlow()
                .distinctUntilChanged()
                .filter { online -> online }
                .collectLatest {
                    syncScheduler.enqueueNow()
                }
        }
        // Intento al arrancar si ya hay red
        if (networkMonitor.isOnline()) {
            syncScheduler.enqueueNow()
        }
    }
}
