package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.migration.Migration
import androidx.sqlite.execSQL

/** Caché local de levantamientos técnicos, aislada por usuario. */
internal val MIGRATION_15_16 = Migration(15, 16) { connection ->
    connection.execSQL(
        """
        CREATE TABLE IF NOT EXISTS technical_survey_cache (
            reservationId TEXT NOT NULL,
            accessUserId TEXT NOT NULL,
            surveyJson TEXT NOT NULL,
            updatedAtMs INTEGER NOT NULL,
            PRIMARY KEY(reservationId, accessUserId)
        )
        """.trimIndent()
    )
    connection.execSQL(
        "CREATE INDEX IF NOT EXISTS index_technical_survey_cache_accessUserId ON technical_survey_cache(accessUserId)"
    )
}
