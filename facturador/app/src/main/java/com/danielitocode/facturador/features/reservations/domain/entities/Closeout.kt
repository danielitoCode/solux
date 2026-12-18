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
    val materialsConfirmedAt: String? = null
)

data class CloseoutPreview(
    val materials: List<ReservationMaterialLine>,
    val labor: List<JobLaborLine>,
    val closeout: JobCloseout?,
    val customerMaterials: List<CustomerProvidedMaterial> = emptyList()
) {
    val materialCost: Double
        get() = materials.sumOf {
            kotlin.math.round(it.quantity * it.unitCost * 100.0) / 100.0
        }

    val materialsCharge: Double
        get() = materials.sumOf { it.lineTotal }

    val laborCost: Double
        get() = labor
            .filter { it.status != "cancelled" }
            .sumOf { it.agreedAmount }

    fun totalCharge(laborCharge: Double, otherCharge: Double): Double =
        materialsCharge + laborCharge.coerceAtLeast(0.0) + otherCharge.coerceAtLeast(0.0)

    fun margin(laborCharge: Double, otherCharge: Double): Double =
        totalCharge(laborCharge, otherCharge) - materialCost - laborCost
}

data class CloseJobInput(
    val reservationId: String,
    val laborCharge: Double,
    val otherCharge: Double,
    val notes: String,
    val operationKey: String,
    val materialsConfirmed: Boolean
)

/** Cancelación financiera atómica (RPC cancel_reservation_job). */
data class CancelJobFinancialInput(
    val reservationId: String,
    val customerCharge: Double,
    val reason: String,
    val notes: String,
    val operationKey: String
)
