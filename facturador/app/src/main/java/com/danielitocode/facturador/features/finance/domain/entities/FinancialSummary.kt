package com.danielitocode.facturador.features.finance.domain.entities

/**
 * Resultado de RPC get_financial_summary (solo admin).
 * Rango por defecto: inicio de mes → ahora.
 */
data class FinancialSummary(
    val salesGross: Double,
    val managedSalesCommission: Double,
    val customerCashIn: Double,
    val customerRefunds: Double,
    val operatingExpenses: Double,
    val inventoryPurchases: Double,
    val laborAccrued: Double,
    val employeeCashOut: Double,
    val estimatedCashFlow: Double,
    val unpaidCustomerCharges: Double
)
