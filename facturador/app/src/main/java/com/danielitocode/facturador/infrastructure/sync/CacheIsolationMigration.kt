package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.migration.Migration
import androidx.sqlite.execSQL

/**
 * Preserva cola, snapshots y cachés. Las mutaciones históricas sin actor verificable
 * se conservan como REJECTED y nunca se ejecutan bajo otra identidad.
 */
internal val MIGRATION_14_15 = Migration(14, 15) { connection ->
    connection.execSQL("ALTER TABLE pending_mutations RENAME TO pending_mutations_v14")
    connection.execSQL("""
        CREATE TABLE pending_mutations (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            type TEXT NOT NULL,
            payloadJson TEXT NOT NULL,
            idempotencyKey TEXT NOT NULL,
            status TEXT NOT NULL,
            attempts INTEGER NOT NULL,
            lastError TEXT,
            actorUserId TEXT NOT NULL,
            createdAtMs INTEGER NOT NULL,
            updatedAtMs INTEGER NOT NULL
        )
    """.trimIndent())
    connection.execSQL("""
        INSERT INTO pending_mutations (
            id, type, payloadJson, idempotencyKey, status, attempts, lastError,
            actorUserId, createdAtMs, updatedAtMs
        )
        SELECT
            id, type, payloadJson, idempotencyKey,
            CASE WHEN actorUserId IS NULL OR TRIM(actorUserId) = ''
                THEN 'REJECTED' ELSE status END,
            attempts,
            CASE WHEN actorUserId IS NULL OR TRIM(actorUserId) = ''
                THEN 'missing_original_actor' ELSE lastError END,
            COALESCE(NULLIF(TRIM(actorUserId), ''), '__unknown_actor__'),
            createdAtMs, updatedAtMs
        FROM pending_mutations_v14
    """.trimIndent())
    connection.execSQL("DROP TABLE pending_mutations_v14")
    connection.execSQL("CREATE UNIQUE INDEX index_pending_mutations_actorUserId_idempotencyKey ON pending_mutations(actorUserId, idempotencyKey)")
    connection.execSQL("CREATE INDEX index_pending_mutations_status_createdAtMs ON pending_mutations(status, createdAtMs)")
    connection.execSQL("CREATE INDEX index_pending_mutations_actorUserId_status_createdAtMs ON pending_mutations(actorUserId, status, createdAtMs)")

    connection.execSQL("ALTER TABLE invoice_snapshots RENAME TO invoice_snapshots_v14")
    connection.execSQL("""
        CREATE TABLE invoice_snapshots (
            reservationId TEXT NOT NULL,
            accessUserId TEXT NOT NULL,
            snapshotJson TEXT NOT NULL,
            savedAtMs INTEGER NOT NULL,
            PRIMARY KEY(reservationId, accessUserId)
        )
    """.trimIndent())
    connection.execSQL("""
        INSERT INTO invoice_snapshots (reservationId, accessUserId, snapshotJson, savedAtMs)
        SELECT reservationId, '__shared__', snapshotJson, savedAtMs
        FROM invoice_snapshots_v14
    """.trimIndent())
    connection.execSQL("DROP TABLE invoice_snapshots_v14")
}
