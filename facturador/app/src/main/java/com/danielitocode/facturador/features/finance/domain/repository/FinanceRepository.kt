package com.danielitocode.facturador.features.finance.domain.repository

import com.danielitocode.facturador.features.finance.domain.entities.Invoice
import com.danielitocode.facturador.features.finance.domain.entities.JobCloseout

interface FinanceRepository {
    suspend fun getInvoices(): Result<List<Invoice>>
    suspend fun getInvoiceById(id: String): Result<Invoice>
    suspend fun getInvoicesByReservation(reservationId: String): Result<List<Invoice>>
    suspend fun createInvoice(invoice: Invoice): Result<Invoice>
    suspend fun updateInvoice(invoice: Invoice): Result<Invoice>
    suspend fun closeJob(closeout: JobCloseout): Result<Invoice>
    suspend fun markPaid(invoiceId: String, paidAt: String?): Result<Invoice>
}
