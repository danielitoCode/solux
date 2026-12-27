package com.danielitocode.facturador.infrastructure.sync

import com.danielitocode.facturador.features.finance.data.datasource.remote.FinanceRemoteDataSource
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.datasource.remote.BusinessEstimateRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationTechnicalSurveyRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.mapper.toCacheEntity
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.infrastructure.cache.ReservationCacheDao
import com.danielitocode.facturador.infrastructure.cache.UserScopedCacheCleaner
import com.danielitocode.facturador.infrastructure.cache.BusinessEstimateDao
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationWorkRemoteDataSource
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

interface MutationExecution {
    suspend fun currentUserId(): String?
    suspend fun execute(type: String, payloadJson: String, expectedActorUserId: String): Result<Unit>
}

/**
 * Ejecuta mutaciones pendientes contra Supabase usando los remote datasources existentes.
 */
class MutationExecutor(
    private val reservationRemote: ReservationRemoteDataSource,
    private val workRemote: ReservationWorkRemoteDataSource,
    private val financeRemote: FinanceRemoteDataSource,
    private val reservationCache: ReservationCacheDao,
    private val businessEstimateRemote: BusinessEstimateRemoteDataSource,
    private val businessEstimateDao: BusinessEstimateDao,
    private val technicalSurveyRemote: ReservationTechnicalSurveyRemoteDataSource,
    private val cacheCleaner: UserScopedCacheCleaner,
    private val json: Json = Json { ignoreUnknownKeys = true }
) : MutationExecution {

    override suspend fun currentUserId(): String? = reservationRemote.currentUserId()

    override suspend fun execute(
        type: String,
        payloadJson: String,
        expectedActorUserId: String
    ): Result<Unit> = runCatching {
        require(expectedActorUserId.isNotBlank()) { "expected_actor_required" }
        val actorUserId = currentUserId() ?: error("Sesión no disponible")
        check(actorUserId == expectedActorUserId) { "actor_session_changed" }
        cacheCleaner.ensureOwner(actorUserId)
        check(currentUserId() == expectedActorUserId) { "actor_session_changed" }
        val root = json.parseToJsonElement(payloadJson).jsonObject
        when (type) {
            MutationTypes.CREATE_RESERVATION -> {
                val created = reservationRemote.createReservation(
                    id = root.string("reservationId"),
                    customerName = root.string("customerName"),
                    customerEmail = root.string("customerEmail"),
                    customerPhone = root.string("customerPhone"),
                    serviceCategory = root.string("serviceCategory"),
                    preferredDate = root.string("preferredDate"),
                    preferredTimeSlot = root.string("preferredTimeSlot"),
                    address = root.stringOrNull("address").orEmpty(),
                    notes = root.stringOrNull("notes")
                )
                val userId = reservationRemote.currentUserId()
                    ?: error("Sesión no disponible")
                reservationCache.upsert(
                    created.toDomain().toCacheEntity().copy(accessUserId = userId)
                )
            }

            MutationTypes.ADD_RESERVATION_MATERIAL -> {
                workRemote.addMaterial(
                    AddMaterialInput(
                        reservationId = root.string("reservationId"),
                        productId = root.string("productId"),
                        quantity = root.double("quantity"),
                        unitCost = root.double("unitCost"),
                        adjustmentType = AdjustmentType.fromDb(root.stringOrNull("adjustmentType")),
                        adjustmentPercent = root.doubleOrNull("adjustmentPercent") ?: 0.0,
                        notes = root.stringOrNull("notes").orEmpty()
                    )
                )
            }

            MutationTypes.CLOSE_RESERVATION_JOB -> {
                workRemote.closeJob(
                    CloseJobInput(
                        operationKey = root.string("operationKey"),
                        reservationId = root.string("reservationId"),
                        laborCharge = root.double("laborCharge"),
                        otherCharge = root.doubleOrNull("otherCharge") ?: 0.0,
                        notes = root.stringOrNull("notes").orEmpty(),
                        materialsConfirmed = root["materialsConfirmed"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: true,
                        exchangeRate = root.double("exchangeRate"),
                        exchangeRateAt = root.string("exchangeRateAt"),
                        exchangeRateSource = root.string("exchangeRateSource")
                    )
                )
            }

            MutationTypes.CANCEL_RESERVATION_JOB -> {
                workRemote.cancelJobFinancial(
                    CancelJobFinancialInput(
                        operationKey = root.string("operationKey"),
                        reservationId = root.string("reservationId"),
                        customerCharge = root.double("customerCharge"),
                        reason = root.string("reason"),
                        notes = root.stringOrNull("notes").orEmpty()
                    )
                )
            }

            MutationTypes.RECORD_CUSTOMER_PAYMENT -> {
                financeRemote.recordCustomerPayment(
                    RecordPaymentInput(
                        operationKey = root.string("operationKey"),
                        chargeOperationId = root.string("chargeOperationId"),
                        amount = root.double("amount"),
                        description = root.stringOrNull("description") ?: "Cobro de cliente",
                        documentReference = root.stringOrNull("documentReference")
                    )
                )
            }

            MutationTypes.SAVE_BUSINESS_ESTIMATE -> {
                val reservationId = root.string("reservationId")
                val state = businessEstimateDao.getSyncState(reservationId)
                val expectedVersion = state?.remoteVersion ?: 0L
                val savedRevision = root["localRevision"]?.jsonPrimitive?.content?.toLongOrNull()
                    ?: -1L
                if (savedRevision < (state?.localRevision ?: 0L)) {
                    // Snapshot antiguo: una revisión posterior ya representa el estado local vigente.
                    Unit
                } else try {
                    val newVersion = businessEstimateRemote.save(
                        reservationId = reservationId,
                        labor = root["labor"]?.takeUnless { it is kotlinx.serialization.json.JsonNull },
                        consumables = root["consumables"]?.jsonArray
                            ?: error("Falta consumables en payload"),
                        customerMaterials = root["customerMaterials"]?.jsonArray
                            ?: error("Falta customerMaterials en payload"),
                        operationKey = root["operationKey"]?.jsonPrimitive?.content
                            ?: "legacy_" + reservationId + "_" + payloadJson.hashCode(),
                        expectedVersion = expectedVersion
                    )
                    businessEstimateDao.markSyncedIfRevisionMatches(
                        reservationId = reservationId,
                        version = newVersion,
                        savedRevision = savedRevision
                    )
                } catch (error: Exception) {
                    val message = error.message.orEmpty()
                    if (message.contains("business_estimate_conflict", ignoreCase = true)) {
                        val remote = businessEstimateRemote.fetch(reservationId)
                        val remoteVersion = remote["version"]?.jsonPrimitive?.content?.toLongOrNull()
                        if (remoteVersion != null) {
                            businessEstimateDao.insertSyncStateIfAbsent(
                                com.danielitocode.facturador.infrastructure.cache.BusinessEstimateSyncStateEntity(
                                    reservationId = reservationId
                                )
                            )
                            businessEstimateDao.markConflict(reservationId, remoteVersion)
                        }
                    }
                    throw error
                }
            }

            MutationTypes.SAVE_TECHNICAL_SURVEY -> {
                technicalSurveyRemote.save(
                    reservationId = root.string("reservationId"),
                    surveyData = root["surveyData"]?.jsonObject
                        ?: error("Falta surveyData en payload")
                )
                Unit
            }

            MutationTypes.UPDATE_RESERVATION_STATUS -> {
                val statusRaw = root.string("status")
                val status = ReservationStatus.fromDb(statusRaw)
                reservationRemote.updateStatus(
                    id = root.string("reservationId"),
                    status = status
                )
            }

            else -> error("Tipo de mutación desconocido: $type")
        }
    }

    private fun kotlinx.serialization.json.JsonObject.string(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull
            ?: error("Falta campo $key en payload")

    private fun kotlinx.serialization.json.JsonObject.stringOrNull(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull

    private fun kotlinx.serialization.json.JsonObject.double(key: String): Double =
        this[key]?.jsonPrimitive?.doubleOrNull
            ?: error("Falta número $key en payload")

    private fun kotlinx.serialization.json.JsonObject.doubleOrNull(key: String): Double? =
        this[key]?.jsonPrimitive?.doubleOrNull
}
