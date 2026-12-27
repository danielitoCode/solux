package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert

@Entity(
    tableName = "technical_survey_cache",
    primaryKeys = ["reservationId", "accessUserId"],
    indices = [Index(value = ["accessUserId"])]
)
data class TechnicalSurveyCacheEntity(
    val reservationId: String,
    val accessUserId: String,
    val surveyJson: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface TechnicalSurveyCacheDao {
    @Query("SELECT * FROM technical_survey_cache WHERE reservationId = :reservationId AND accessUserId = :userId LIMIT 1")
    suspend fun get(reservationId: String, userId: String): TechnicalSurveyCacheEntity?

    @Upsert
    suspend fun upsert(entity: TechnicalSurveyCacheEntity)

    @Query("DELETE FROM technical_survey_cache WHERE accessUserId = :userId")
    suspend fun deleteForUser(userId: String)
}
