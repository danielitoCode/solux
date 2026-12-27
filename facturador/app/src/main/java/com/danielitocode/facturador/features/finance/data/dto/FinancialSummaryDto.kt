package com.danielitocode.facturador.features.finance.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FinancialSummaryDto(
    @SerialName("sales_gross") val salesGross: Double = 0.0,
    @SerialName("managed_sales_commission") val managedSalesCommission: Double = 0.0,
    @SerialName("customer_cash_in") val customerCashIn: Double = 0.0,
    @SerialName("customer_refunds") val customerRefunds: Double = 0.0,
    @SerialName("operating_expenses") val operatingExpenses: Double = 0.0,
    @SerialName("inventory_purchases") val inventoryPurchases: Double = 0.0,
    @SerialName("labor_accrued") val laborAccrued: Double = 0.0,
    @SerialName("employee_cash_out") val employeeCashOut: Double = 0.0,
    @SerialName("estimated_cash_flow") val estimatedCashFlow: Double = 0.0,
    @SerialName("unpaid_customer_charges") val unpaidCustomerCharges: Double = 0.0
)
