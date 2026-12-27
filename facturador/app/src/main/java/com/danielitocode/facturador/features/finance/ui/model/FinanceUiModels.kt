package com.danielitocode.facturador.features.finance.ui.model

import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.FinancialSummary

data class FinanceListUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val charges: List<CustomerCharge> = emptyList(),
    val filterOutstandingOnly: Boolean = true,
    val summary: FinancialSummary? = null,
    val summaryUnavailable: Boolean = false,
    val errorMessage: String? = null
) {
    val visibleCharges: List<CustomerCharge>
        get() = if (filterOutstandingOnly) {
            charges.filter { !it.isFullyPaid }
        } else {
            charges
        }

    val totalOutstanding: Double
        get() = summary?.unpaidCustomerCharges
            ?: charges.sumOf { it.outstanding }
}

data class ChargeDetailUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val charge: CustomerCharge? = null,
    val payments: List<FinancialOperation> = emptyList(),
    val paymentAmount: String = "",
    val paymentDescription: String = "Cobro de cliente",
    val documentReference: String = "",
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val canPay: Boolean
        get() = charge != null &&
            !charge.isFullyPaid &&
            !isSaving &&
            (paymentAmount.toDoubleOrNull() ?: 0.0) > 0.0
}
