package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationTechnicalSurveyRemoteDataSource
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationTechnicalSurvey
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ReservationTechnicalSurveyRepository(
    private val remote: ReservationTechnicalSurveyRemoteDataSource
) {
    suspend fun get(reservationId: String): ReservationTechnicalSurvey? {
        val row = remote.fetch(reservationId) ?: return null
        val data = row["survey_data"]?.jsonObject ?: return null
        return ReservationTechnicalSurvey(
            reservationId = reservationId,
            panelCount = data["panel_count"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
            baseCount = data["base_count"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
            roofType = data["roof_type"]?.jsonPrimitive?.content.orEmpty(),
            weldingRequired = data["welding_required"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false,
            supportBeam = data["support_beam"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content?.toBooleanStrictOrNull()
        )
    }

    suspend fun save(survey: ReservationTechnicalSurvey): String =
        remote.save(survey.reservationId, survey.toJson())
}