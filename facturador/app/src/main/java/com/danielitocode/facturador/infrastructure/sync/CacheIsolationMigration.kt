package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.migration.Migration
import androidx.sqlite.execSQL

/**
 * Las colas antiguas carecen de propietario fiable y los snapshots no tenían ámbito de usuario.
 * Datos de prueba se purgan; nunca se atribuyen a la cuenta que inicia sesión.
 */
internal val MIGRATION_14_15 = Migration(14, 15) { connection ->
    connection.execSQL("DROP TABLE IF EXISTS pending_mutations")
    connection.execSQL("""
        CREATE TABLE IF NOT EXISTS pending_mutations (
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
    connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_pending_mutations_actorUserId_idempotencyKey ON pending_mutations(actorUserId, idempotencyKey)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS index_pending_mutations_status_createdAtMs ON pending_mutations(status, createdAtMs)")
    connection.execSQL("CREATE INDEX IF NOT EXISTS index_pending_mutations_actorUserId_status_createdAtMs ON pending_mutations(actorUserId, status, createdAtMs)")
    connection.execSQL("DROP TABLE IF EXISTS invoice_snapshots")
    connection.execSQL("""
        CREATE TABLE IF NOT EXISTS invoice_snapshots (
            reservationId TEXT NOT NULL,
            accessUserId TEXT NOT NULL,
            snapshotJson TEXT NOT NULL,
            savedAtMs INTEGER NOT NULL,
            PRIMARY KEY(reservationId, accessUserId)
        )
    """.trimIndent())

    // Purga de cachés privadas heredadas sin propietario verificable.
    connection.execSQL("DELETE FROM cached_reservations")
    connection.execSQL("DELETE FROM cached_reservation_materials")
    connection.execSQL("DELETE FROM cached_reservation_work_access")
    connection.execSQL("DELETE FROM cached_customer_charges")
    connection.execSQL("DELETE FROM cached_financial_operations")
    connection.execSQL("DELETE FROM labor_estimates")
    connection.execSQL("DELETE FROM reservation_consumable_estimates")
    connection.execSQL("DELETE FROM customer_provided_materials")
    connection.execSQL("DELETE FROM business_estimate_sync_state")
}
