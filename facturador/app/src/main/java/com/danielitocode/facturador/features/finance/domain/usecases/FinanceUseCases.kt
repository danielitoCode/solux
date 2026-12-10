package com.danielitocode.facturador.features.finance.domain.usecases

import com.danielitocode.facturador.features.finance.domain.entities.Invoice
import com.danielitocode.facturador.features.finance.domain.entities.JobCloseout
import com.danielitocode.facturador.features.finance.domain.repository.FinanceRepository

class GetInvoicesUseCase(
    private val repository: FinanceRepository
) {
    suspend operator fun invoke(): Result<List<Invoice>> = repository.getInvoices()
}

class CreateInvoiceUseCase(
    private val repository: FinanceRepository
) {
    suspend operator fun invoke(invoice: Invoice): Result<Invoice> = repository.createInvoice(invoice)
}

class CloseJobUseCase(
    private val repository: FinanceRepository
) {
    /**
     * Financial closeout — only path that should transition a reservation to COMPLETED
     * (same philosophy as Solux web JobCloseoutPanel).
     */
    suspend operator fun invoke(closeout: JobCloseout): Result<Invoice> = repository.closeJob(closeout)
}

class MarkInvoicePaidUseCase(
    private val repository: FinanceRepository
) {
    suspend operator fun invoke(invoiceId: String, paidAt: String? = null): Result<Invoice> =
        repository.markPaid(invoiceId, paidAt)
}
