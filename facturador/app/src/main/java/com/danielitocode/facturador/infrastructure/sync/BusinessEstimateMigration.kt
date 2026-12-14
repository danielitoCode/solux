package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.migration.Migration

/**
 * Añade almacenamiento independiente para previsiones y materiales del cliente.
 * Las tablas de consumos reales existentes permanecen intactas.
 */
internal val MIGRATION_3_4 = Migration(3, 4) { connection ->
    connection.executeSQL(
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
    connection.executeSQL(
        "CREATE INDEX IF NOT EXISTS index_labor_estimates_reservationId ON labor_estimates(reservationId)"
    )
    connection.executeSQL(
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
    connection.executeSQL(
        "CREATE INDEX IF NOT EXISTS index_reservation_consumable_estimates_reservationId ON reservation_consumable_estimates(reservationId)"
    )
    connection.executeSQL(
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
    connection.executeSQL(
        "CREATE INDEX IF NOT EXISTS index_customer_provided_materials_reservationId ON customer_provided_materials(reservationId)"
    )
    connection.executeSQL(
        "CREATE INDEX IF NOT EXISTS index_customer_provided_materials_consumableEstimateId ON customer_provided_materials(consumableEstimateId)"
    )
}
