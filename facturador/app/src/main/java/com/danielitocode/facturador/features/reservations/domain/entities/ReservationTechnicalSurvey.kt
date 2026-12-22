package com.danielitocode.facturador.features.reservations.domain.entities

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class ReservationTechnicalSurvey(
    val reservationId: String,
    val panelCount: Int,
    val baseCount: Int,
    val roofType: String,
    val weldingRequired: Boolean,
    val supportBeam: Boolean?
) {
    fun toJson() = buildJsonObject {
        put("panel_count", JsonPrimitive(panelCount))
        put("base_count", JsonPrimitive(baseCount))
        put("roof_type", JsonPrimitive(roofType))
        put("welding_required", JsonPrimitive(weldingRequired))
        put("support_beam", supportBeam?.let { JsonPrimitive(it) } ?: JsonNull)
    }
}