package com.danielitocode.facturador.infrastructure.sync

/** Tipos de mutación encolables (payload JSON). */
object MutationTypes {
    const val ADD_RESERVATION_MATERIAL = "add_reservation_material"
    const val CLOSE_RESERVATION_JOB = "close_reservation_job"
    const val CANCEL_RESERVATION_JOB = "cancel_reservation_job"
    const val RECORD_CUSTOMER_PAYMENT = "record_customer_payment"
    const val UPDATE_RESERVATION_STATUS = "update_reservation_status"
    const val CREATE_RESERVATION = "create_reservation"
    const val SAVE_BUSINESS_ESTIMATE = "save_business_estimate"
    const val SAVE_TECHNICAL_SURVEY = "save_technical_survey"
}

enum class MutationStatus {
    PENDING,
    RUNNING,
    FAILED,
    REJECTED,
    CONFLICT,
    RESOLVED
}

enum class ConflictResolution {
    USE_REMOTE,
    KEEP_LOCAL
}
