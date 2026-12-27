package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.migration.Migration
import androidx.sqlite.execSQL

/**
 * Añade almacenamiento independiente para previsiones y materiales del cliente.
 * Las tablas de consumos reales existentes permanecen intactas.
 */
internal val MIGRATION_3_4 = Migration(3, 4) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS labor_estimates (
            id TEXT NOT NULL,
            reservationId TEXT NOT NULL,
            panelCount INTEGER NOT NULL,
            panelInstallationAmount TEXT NOT NULL,
            baseInstallationAmount TEXT NOT NULL,
            roofAdjustmentPercent TEXT NOT NULL,
            roofAdjustmentAmount TEXT NOT NULL,
            backupInstallationPowerKw TEXT,
            backupInstallationAmount TEXT NOT NULL,
            groundingAmount TEXT NOT NULL,
            calculatedCost TEXT NOT NULL,
            originalAmount TEXT NOT NULL,
            discountAmount TEXT NOT NULL,
            finalAmount TEXT NOT NULL,
            policyVersion TEXT NOT NULL,
            createdBy TEXT NOT NULL,
            PRIMARY KEY(id)
        )
        """.trimIndent()
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS index_labor_estimates_reservationId ON labor_estimates(reservationId)"
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS reservation_consumable_estimates (
            id TEXT NOT NULL,
            reservationId TEXT NOT NULL,
            productId TEXT,
            description TEXT NOT NULL,
            quantity TEXT NOT NULL,
            unit TEXT NOT NULL,
            estimatedUnitCost TEXT NOT NULL,
            notes TEXT NOT NULL,
            PRIMARY KEY(id)
        )
        """.trimIndent()
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS index_reservation_consumable_estimates_reservationId ON reservation_consumable_estimates(reservationId)"
    )
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS customer_provided_materials (
            id TEXT NOT NULL,
            reservationId TEXT NOT NULL,
            consumableEstimateId TEXT,
            productId TEXT,
            description TEXT NOT NULL,
            quantity TEXT NOT NULL,
            unit TEXT NOT NULL,
            recordedBy TEXT NOT NULL,
            notes TEXT NOT NULL,
            PRIMARY KEY(id)
        )
        """.trimIndent()
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS index_customer_provided_materials_reservationId ON customer_provided_materials(reservationId)"
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS index_customer_provided_materials_consumableEstimateId ON customer_provided_materials(consumableEstimateId)"
    )
}


/** Estado de sincronización y conflictos por trabajo. */
internal val MIGRATION_4_5 = Migration(4, 5) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS business_estimate_sync_state (
            reservationId TEXT NOT NULL,
            remoteVersion INTEGER NOT NULL DEFAULT 0,
            localRevision INTEGER NOT NULL DEFAULT 0,
            hasLocalChanges INTEGER NOT NULL DEFAULT 0,
            hasConflict INTEGER NOT NULL DEFAULT 0,
            conflictRemoteVersion INTEGER,
            lastSyncedAtMs INTEGER,
            PRIMARY KEY(reservationId)
        )
        """.trimIndent()
    )
    connection.execSQL(
        """
        INSERT OR IGNORE INTO business_estimate_sync_state (
            reservationId, remoteVersion, localRevision, hasLocalChanges
        )
        SELECT reservationId, 0, 0, 1
        FROM (
            SELECT reservationId FROM labor_estimates
            UNION
            SELECT reservationId FROM reservation_consumable_estimates
            UNION
            SELECT reservationId FROM customer_provided_materials
        )
        """.trimIndent()
    )
}


/** Aísla las reservas en caché por usuario autenticado. */
internal val MIGRATION_5_6 = Migration(5, 6) { connection ->
    connection.execSQL(
        "ALTER TABLE cached_reservations ADD COLUMN accessUserId TEXT"
    )
}


/** Aísla materiales en caché por usuario autenticado. */
internal val MIGRATION_6_7 = Migration(6, 7) { connection ->
    connection.execSQL(
        "ALTER TABLE cached_reservation_materials ADD COLUMN accessUserId TEXT"
    )
}


/** Impide ejecutar operaciones antiguas bajo una sesión distinta a su autor. */
internal val MIGRATION_7_8 = Migration(7, 8) { connection ->
    connection.execSQL(
        "ALTER TABLE pending_mutations ADD COLUMN actorUserId TEXT"
    )
    connection.execSQL(
        """
        UPDATE pending_mutations
        SET status = 'REJECTED', lastError = 'missing_original_actor'
        WHERE status IN ('PENDING', 'FAILED', 'RUNNING')
        """.trimIndent()
    )
}


/** Guarda permisos de asignación por usuario para operaciones offline. */
internal val MIGRATION_8_9 = Migration(8, 9) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS cached_reservation_work_access (
            reservationId TEXT NOT NULL,
            accessUserId TEXT NOT NULL,
            engineerId TEXT,
            activeOperatorIds TEXT NOT NULL,
            cachedAtMs INTEGER NOT NULL,
            PRIMARY KEY(reservationId, accessUserId)
        )
        """.trimIndent()
    )
}


/** Conserva snapshot confirmado de factura para emisión y compartición offline. */
internal val MIGRATION_10_11 = Migration(10, 11) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS invoice_snapshots (
            reservationId TEXT NOT NULL,
            snapshotJson TEXT NOT NULL,
            savedAtMs INTEGER NOT NULL,
            PRIMARY KEY(reservationId)
        )
        """.trimIndent()
    )
}


/** Índice sincronizado de documentos; independiente del archivo PDF local. */
internal val MIGRATION_11_12 = Migration(11, 12) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS invoice_document_index (
            reservationId TEXT NOT NULL,
            accessUserId TEXT NOT NULL,
            closeoutId TEXT NOT NULL,
            closedAt TEXT NOT NULL,
            totalCharge REAL NOT NULL,
            materialsConfirmedBy TEXT,
            materialsConfirmedAt TEXT NOT NULL,
            syncedAtMs INTEGER NOT NULL,
            PRIMARY KEY(reservationId, accessUserId)
        )
        """.trimIndent()
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS index_invoice_document_index_accessUserId_closedAt ON invoice_document_index(accessUserId, closedAt)"
    )
}


/** Clasifica productos de soporte en caché; los productos existentes quedan desmarcados. */
internal val MIGRATION_12_13 = Migration(12, 13) { connection ->
    connection.execSQL(
        "ALTER TABLE cached_consumable_products ADD COLUMN isSupportMaterial INTEGER NOT NULL DEFAULT 0"
    )
}


/** Repara el índice documental en instalaciones que migraron con un esquema incompleto. */
internal val MIGRATION_13_14 = Migration(13, 14) { connection ->
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS index_invoice_document_index_accessUserId_closedAt ON invoice_document_index(accessUserId, closedAt)"
    )
}
