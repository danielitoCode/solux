package com.danielitocode.facturador.features.reservations.data.mapper

import com.danielitocode.facturador.infrastructure.cache.ConsumableEstimateEntity
import com.danielitocode.facturador.infrastructure.cache.CustomerProvidedMaterialEntity
import com.danielitocode.facturador.infrastructure.cache.LaborEstimateEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class RemoteBusinessEstimateSnapshot(
    val reservationId: String,
    val version: Long,
    val labor: LaborEstimateEntity?,
    val consumables: List<ConsumableEstimateEntity>,
    val customerMaterials: List<CustomerProvidedMaterialEntity>
)

fun JsonObject.toBusinessEstimateSnapshot(): RemoteBusinessEstimateSnapshot {
    val reservationId = required("reservation_id")
    val laborElement = this["labor"]
    val labor = if (laborElement == null || laborElement is JsonNull) null else {
        val item = laborElement.jsonObject
        LaborEstimateEntity(
            id = item.required("id"),
            reservationId = reservationId,
            panelCount = item.required("panel_count").toInt(),
            panelInstallationAmount = item.required("panel_installation_amount"),
            baseInstallationAmount = item.required("base_installation_amount"),
            roofAdjustmentPercent = item.required("roof_adjustment_percent"),
            roofAdjustmentAmount = item.required("roof_adjustment_amount"),
            backupInstallationPowerKw = item.optional("backup_installation_power_kw"),
            backupInstallationAmount = item.required("backup_installation_amount"),
            groundingAmount = item.required("grounding_amount"),
            calculatedCost = item.required("calculated_cost"),
            originalAmount = item.required("original_amount"),
            discountAmount = item.required("discount_amount"),
            finalAmount = item.required("final_amount"),
            policyVersion = item.required("policy_version"),
            createdBy = item.required("created_by")
        )
    }
    val consumables = (this["consumables"] as? JsonArray ?: JsonArray(emptyList()))
        .map { element ->
            val item = element.jsonObject
            ConsumableEstimateEntity(
                id = item.required("id"),
                reservationId = reservationId,
                productId = item.optional("product_id"),
                description = item.required("description"),
                quantity = item.required("quantity"),
                unit = item.required("unit"),
                estimatedUnitCost = item.required("estimated_unit_cost"),
                notes = item.optional("notes").orEmpty(),
                currency = item.optional("currency") ?: "CUP"
            )
        }
    val customerMaterials = (this["customer_materials"] as? JsonArray ?: JsonArray(emptyList()))
        .map { element ->
            val item = element.jsonObject
            CustomerProvidedMaterialEntity(
                id = item.required("id"),
                reservationId = reservationId,
                consumableEstimateId = item.optional("consumable_estimate_id"),
                productId = item.optional("product_id"),
                description = item.required("description"),
                quantity = item.required("quantity"),
                unit = item.required("unit"),
                recordedBy = item.required("recorded_by"),
                notes = item.optional("notes").orEmpty()
            )
        }
    return RemoteBusinessEstimateSnapshot(
        reservationId = reservationId,
        version = this.required("version").toLong(),
        labor = labor,
        consumables = consumables,
        customerMaterials = customerMaterials
    )
}

private fun JsonObject.required(key: String): String =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content
        ?: error("Falta campo remoto $key")

private fun JsonObject.optional(key: String): String? =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content
