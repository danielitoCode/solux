package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationTechnicalSurveyRemoteDataSource
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationTechnicalSurvey
import com.danielitocode.facturador.infrastructure.cache.UserScopedCacheCleaner
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.MutationTypes
import com.danielitocode.facturador.infrastructure.sync.TechnicalSurveyCacheDao
import com.danielitocode.facturador.infrastructure.sync.TechnicalSurveyCacheEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

class ReservationTechnicalSurveyRepository(
    private val remote: ReservationTechnicalSurveyRemoteDataSource,
    private val cache: TechnicalSurveyCacheDao,
    private val mutationQueue: MutationQueue,
    private val authRepository: AuthRepository,
    private val cacheCleaner: UserScopedCacheCleaner,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    suspend fun get(reservationId: String): ReservationTechnicalSurvey? {
        require(reservationId.isNotBlank())
        val user = authRepository.getSessionUser().getOrThrow() ?: error("Sesión no disponible")
        cacheCleaner.assertOwner(user.id)
        val local = cache.get(reservationId, user.id)
        if (local != null) return decodeSurvey(reservationId, json.parseToJsonElement(local.surveyJson).jsonObject)

        val row = remote.fetch(reservationId) ?: return null
        val data = row["survey_data"]?.jsonObject ?: return null
        cache.upsert(
            TechnicalSurveyCacheEntity(
                reservationId = reservationId,
                accessUserId = user.id,
                surveyJson = data.toString()
            )
        )
        return decodeSurvey(reservationId, data)
    }

    suspend fun save(survey: ReservationTechnicalSurvey): String {
        require(survey.reservationId.isNotBlank())
        val user = authRepository.getSessionUser().getOrThrow() ?: error("Sesión no disponible")
        cacheCleaner.assertOwner(user.id)
        val data = survey.toJson()
        val payload = buildJsonObject {
            put("reservationId", survey.reservationId)
            put("surveyData", data)
        }
        cache.upsert(
            TechnicalSurveyCacheEntity(
                reservationId = survey.reservationId,
                accessUserId = user.id,
                surveyJson = data.toString()
            )
        )
        mutationQueue.enqueuePending(
            type = MutationTypes.SAVE_TECHNICAL_SURVEY,
            payload = payload,
            idempotencyKey = "technical_survey_${survey.reservationId}_${UUID.randomUUID()}"
        ).getOrThrow()
        return "queued"
    }

    private fun decodeSurvey(
        reservationId: String,
        data: kotlinx.serialization.json.JsonObject
    ) = ReservationTechnicalSurvey(
        reservationId = reservationId,
        panelCount = data["panel_count"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
        baseCount = data["base_count"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
        roofType = data["roof_type"]?.jsonPrimitive?.content.orEmpty(),
        weldingRequired = data["welding_required"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false,
        supportBeam = data["support_beam"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content?.toBooleanStrictOrNull()
    )

    private fun ReservationTechnicalSurvey.toJson() = buildJsonObject {
        put("panel_count", panelCount)
        put("base_count", baseCount)
        put("roof_type", roofType)
        put("welding_required", weldingRequired)
        if (supportBeam == null) put("support_beam", JsonNull) else put("support_beam", supportBeam)
    }
}
