package com.danielitocode.facturador.features.reservations.domain.entities

data class JobLaborLine(
    val roleDescription: String,
    val hours: Double,
    val agreedAmount: Double,
    val status: String
)

data class JobCloseout(
    val id: String,
    val materialCost: Double,
    val materialsCharge: Double,
    val laborCost: Double,
    val laborCharge: Double,
    val otherCharge: Double,
    val totalCharge: Double,
    val estimatedMargin: Double,
    val notes: String,
    val closedAt: String,
    val materialsConfirmedBy: String? = null,
    val materialsConfirmedAt: String? = null,
    val materialCostUsd: Double = 0.0,
    val materialsChargeUsd: Double = 0.0,
    val exchangeRate: Double? = null,
    val exchangeRateAt: String? = null,
    val exchangeRateSource: String? = null
)

data class CloseoutPreview(
    val materials: List<ReservationMaterialLine>,
    val labor: List<JobLaborLine>,
    val closeout: JobCloseout?,
    val customerMaterials: List<CustomerProvidedMaterial> = emptyList(),
    val exchangeRate: Double? = closeout?.exchangeRate,
    val exchangeRateAt: String? = closeout?.exchangeRateAt,
    val exchangeRateSource: String? = closeout?.exchangeRateSource
) {
    val materialCost: Double
        get() = materials.sumOf {
            kotlin.math.round(it.quantity * it.unitCost * 100.0) / 100.0
        }

    val materialsCharge: Double
        get() = materials.sumOf { it.lineTotal }

    val materialsChargeUsd: Double
        get() = exchangeRate?.takeIf { it > 0.0 }?.let { materialsCharge / it } ?: 0.0

    val laborCost: Double
        get() = labor
            .filter { it.status != "cancelled" }
            .sumOf { it.agreedAmount }

    fun totalCharge(laborCharge: Double, otherCharge: Double): Double =
        (if (exchangeRate != null && exchangeRate > 0.0) materialsChargeUsd else 0.0) + laborCharge.coerceAtLeast(0.0) + otherCharge.coerceAtLeast(0.0)

    fun margin(laborCharge: Double, otherCharge: Double): Double =
        totalCharge(laborCharge, otherCharge) - (if (exchangeRate != null && exchangeRate > 0.0) materialCost / exchangeRate else 0.0) - laborCost
}

data class CloseJobInput(
    val reservationId: String,
    val laborCharge: Double,
    val otherCharge: Double,
    val notes: String,
    val operationKey: String,
    val materialsConfirmed: Boolean,
    val exchangeRate: Double,
    val exchangeRateAt: String,
    val exchangeRateSource: String
)

/** Cancelación financiera atómica (RPC cancel_reservation_job). */
data class CancelJobFinancialInput(
    val reservationId: String,
    val customerCharge: Double,
    val reason: String,
    val notes: String,
    val operationKey: String
)
