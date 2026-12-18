package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "pending_mutations",
    indices = [
        Index(value = ["status", "createdAtMs"]),
        Index(value = ["actorUserId", "idempotencyKey"], unique = true),
        Index(value = ["actorUserId", "status", "createdAtMs"])
    ]
)
data class PendingMutationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    /** JSON serializado del payload de la operación. */
    val payloadJson: String,
    /** Clave única para no duplicar la misma acción (p.ej. operation_key del RPC). */
    val idempotencyKey: String,
    val status: String = MutationStatus.PENDING.name,
    val attempts: Int = 0,
    val lastError: String? = null,
    val actorUserId: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)
