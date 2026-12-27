package com.danielitocode.facturador.infrastructure.sync

import kotlinx.coroutines.sync.Mutex

/**
 * Serializa cambios de identidad con mutaciones remotas.
 * Evita cambiar JWT entre validación de actor y ejecución RPC.
 */
object ActorSessionLock {
    val mutex = Mutex()
}
