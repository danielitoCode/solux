package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.migration.Migration
import androidx.sqlite.execSQL

/** Tabla de tipo de cambio USD/EUR → CUP (Directorios Cubanos). */
internal val MIGRATION_9_10 = Migration(9, 10) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS exchange_rates (
            id TEXT NOT NULL,
            usdReference REAL NOT NULL,
            euroReference REAL NOT NULL,
            updatedAt TEXT NOT NULL,
            source TEXT NOT NULL,
            PRIMARY KEY(id)
        )
        """.trimIndent()
    )
}
