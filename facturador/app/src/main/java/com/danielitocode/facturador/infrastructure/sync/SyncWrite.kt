package com.danielitocode.facturador.infrastructure.sync

/**
 * Resultado de una escritura que puede quedar pendiente de sync.
 */
data class SyncWrite<T>(
    val data: T,
    val queued: Boolean
) {
    fun message(
        synced: String,
        queuedMsg: String = "Guardado. Se sincronizará al tener red."
    ): String = if (queued) queuedMsg else synced
}

fun QueueResult.toQueuedFlag(): Boolean = this is QueueResult.Queued
