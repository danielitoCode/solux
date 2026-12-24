package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.data.repository.CustomerQuotationRepository
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerQuotation
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerQuotationLine
import com.danielitocode.facturador.features.reservations.domain.usecases.GetBusinessEstimateUseCase
import com.danielitocode.facturador.features.exchange.domain.usecases.GetFreshExchangeUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ObserveBusinessEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationByIdUseCase
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class CustomerQuotationUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val canWrite: Boolean = false,
    val canShare: Boolean = false,
    val hasPersistedQuotation: Boolean = false,
    val userId: String = "",
    val quotation: CustomerQuotation? = null,
    val recipient: String = "",
    val includesBreakdown: Boolean = true,
    val laborAmount: String = "0",
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class CustomerQuotationViewModel(
    private val reservationId: String,
    private val repository: CustomerQuotationRepository,
    private val getEstimate: GetBusinessEstimateUseCase,
    private val observeEstimate: ObserveBusinessEstimateUseCase,
    private val getReservation: GetReservationByIdUseCase,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getFreshExchange: GetFreshExchangeUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(CustomerQuotationUiState())
    val uiState: StateFlow<CustomerQuotationUiState> = _uiState.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val user = getSessionUser().getOrNull()
            val reservation = getReservation(reservationId).getOrNull()
            val allowedRole = user?.isActive == true &&
                (user.role == UserRole.ADMIN || user.role == UserRole.ENGINEER)
            val editableStatus = reservation?.status in listOf(
                com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus.PENDING,
                com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus.CONFIRMED
            )
            val canWrite = allowedRole && editableStatus &&
                hasJobActionPermission("jobs.quotation.write")
            val canShare = allowedRole && editableStatus &&
                hasJobActionPermission("jobs.quotation.share")
            val hasQuotationAccess = allowedRole && (
                hasJobActionPermission("jobs.quotation.write") ||
                hasJobActionPermission("jobs.quotation.share")
            )
            if (!hasQuotationAccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        canWrite = false,
                        canShare = false,
                        errorMessage = "Cotización disponible únicamente para Admin o Engineer con permisos."
                    )
                }
                return@launch
            }
            val existing = runCatching { repository.get(reservationId) }.getOrNull()
            val estimate = getEstimate(reservationId).getOrNull()
            val draft = existing ?: estimate?.let { business ->
                CustomerQuotation(
                    reservationId = reservationId,
                    recipient = reservation?.customerEmail.orEmpty(),
                    includesBreakdown = true,
                    laborAmount = business.labor?.finalAmount ?: BigDecimal.ZERO,
                    lines = business.consumables.map { line ->
                        CustomerQuotationLine(
                            productId = line.productId,
                            description = line.description,
                            quantity = line.quantity,
                            unit = line.unit,
                            unitPrice = line.estimatedUnitCost,
                            notes = line.notes,
                            currency = "CUP"
                        )
                    }
                )
            }
            val initialDraft = if (draft != null && draft.exchangeRate == null) {
                getFreshExchange().getOrNull()?.let { exchange ->
                    draft.copy(
                        exchangeRate = BigDecimal.valueOf(exchange.usdReference.toDouble()),
                        exchangeRateAt = exchange.updatedAt,
                        exchangeRateSource = exchange.source
                    )
                } ?: draft
            } else draft
            _uiState.update {
                it.copy(
                    isLoading = false,
                    canWrite = canWrite,
                    canShare = canShare,
                    hasPersistedQuotation = existing?.exchangeRate != null && existing.exchangeRateAt != null,
                    userId = user?.id.orEmpty(),
                    quotation = initialDraft,
                    recipient = initialDraft?.recipient ?: reservation?.customerEmail.orEmpty(),
                    includesBreakdown = initialDraft?.includesBreakdown ?: true,
                    laborAmount = initialDraft?.laborAmount?.toPlainString() ?: "0",
                    errorMessage = if (initialDraft == null) "No se pudo cargar la previsión de negocio." else null
                )
            }

            observeEstimate(reservationId).collectLatest { business ->
                _uiState.update { current ->
                    val previous = current.quotation
                    val laborWasEdited = previous != null &&
                        current.laborAmount != previous.laborAmount.toPlainString()
                    val refreshed = CustomerQuotation(
                        reservationId = reservationId,
                        recipient = current.recipient,
                        includesBreakdown = current.includesBreakdown,
                        exchangeRate = previous?.exchangeRate,
                        exchangeRateAt = previous?.exchangeRateAt,
                        exchangeRateSource = previous?.exchangeRateSource,
                        updatedAt = previous?.updatedAt,
                        sharedAt = previous?.sharedAt,
                        sharedVia = previous?.sharedVia,
                        laborAmount = if (laborWasEdited) {
                            current.laborAmount.toBigDecimalOrNull() ?: business.labor?.finalAmount ?: BigDecimal.ZERO
                        } else {
                            business.labor?.finalAmount ?: BigDecimal.ZERO
                        },
                        lines = business.consumables.map { line ->
                            val previousLine = previous?.lines?.firstOrNull {
                                it.productId == line.productId && it.description == line.description
                            }
                            CustomerQuotationLine(
                                productId = line.productId,
                                description = line.description,
                                quantity = line.quantity,
                                unit = line.unit,
                                unitPrice = previousLine?.unitPrice ?: line.estimatedUnitCost,
                                notes = line.notes,
                                currency = previousLine?.currency ?: "CUP"
                            )
                        }
                    )
                    val changed = previous != refreshed
                    current.copy(
                        quotation = refreshed,
                        laborAmount = refreshed.laborAmount.toPlainString(),
                        hasPersistedQuotation = current.hasPersistedQuotation && !changed,
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun onRecipient(value: String) = _uiState.update { it.copy(recipient = value, hasPersistedQuotation = false, successMessage = null) }
    fun onBreakdown(value: Boolean) = _uiState.update { it.copy(includesBreakdown = value, hasPersistedQuotation = false, successMessage = null) }
    fun onLaborAmount(value: String) = _uiState.update { it.copy(laborAmount = value, hasPersistedQuotation = false, successMessage = null) }

    fun onLinePrice(index: Int, value: String) {
        val current = _uiState.value.quotation ?: return
        val price = value.toBigDecimalOrNull() ?: return
        if (price < BigDecimal.ZERO) return
        val updated = current.lines.toMutableList()
        if (index !in updated.indices) return
        updated[index] = updated[index].copy(unitPrice = price)
        _uiState.update { it.copy(quotation = current.copy(lines = updated), hasPersistedQuotation = false, successMessage = null) }
    }

    fun save(): CustomerQuotation? {
        val state = _uiState.value
        if (!state.canWrite || state.isSaving) return null
        val current = state.quotation ?: return null
        val labor = state.laborAmount.toBigDecimalOrNull()
        if (labor == null || labor < BigDecimal.ZERO) {
            _uiState.update { it.copy(errorMessage = "Importe de mano de obra inválido.") }
            return null
        }
        val quotation = current.copy(
            recipient = state.recipient.trim(),
            includesBreakdown = state.includesBreakdown,
            laborAmount = labor
        )
        viewModelScope.launch {
            val reservation = getReservation(reservationId).getOrNull()
            if (reservation?.status !in listOf(
                    com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus.PENDING,
                    com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus.CONFIRMED
                )) {
                _uiState.update { it.copy(canWrite = false, canShare = false, errorMessage = "La cotización solo puede modificarse en reservas pending o confirmed.") }
                return@launch
            }
            if (!hasJobActionPermission("jobs.quotation.write")) {
                _uiState.update { it.copy(errorMessage = "Permiso jobs.quotation.write requerido.") }
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            val exchange = getFreshExchange().getOrElse { error ->
                _uiState.update { it.copy(isSaving = false, errorMessage = "No se pudo obtener tasa USD/CUP actual: ${error.message}") }
                return@launch
            }
            val quotationWithRate = quotation.copy(
                exchangeRate = BigDecimal.valueOf(exchange.usdReference.toDouble()),
                exchangeRateAt = exchange.updatedAt,
                exchangeRateSource = exchange.source
            )
            runCatching { repository.save(quotationWithRate) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            quotation = quotationWithRate,
                            hasPersistedQuotation = true,
                            successMessage = "Cotización guardada. Importe preliminar, no factura."
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = error.message ?: "No se pudo guardar la cotización.")
                    }
                }
        }
        return quotation
    }

    suspend fun isShareAllowedNow(): Boolean {
        val reservation = getReservation(reservationId).getOrNull()
        val allowedStatus = reservation?.status in listOf(
            com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus.PENDING,
            com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus.CONFIRMED
        )
        val allowed = allowedStatus && _uiState.value.canShare &&
            hasJobActionPermission("jobs.quotation.share")
        if (!allowed) {
            _uiState.update {
                it.copy(
                    canWrite = if (allowedStatus) it.canWrite else false,
                    canShare = false,
                    errorMessage = "La cotización no puede compartirse: requiere reserva pending o confirmed y permiso vigente."
                )
            }
        }
        return allowed
    }

    fun recordShare(channel: String) {
        val state = _uiState.value
        viewModelScope.launch {
            val reservation = getReservation(reservationId).getOrNull()
            if (reservation?.status !in listOf(
                    com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus.PENDING,
                    com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus.CONFIRMED
                )) {
                _uiState.update {
                    it.copy(
                        canWrite = false,
                        canShare = false,
                        errorMessage = "La cotización no puede compartirse en reservas fuera de pending o confirmed."
                    )
                }
                return@launch
            }
            if (!state.canShare || !hasJobActionPermission("jobs.quotation.share")) {
                _uiState.update { it.copy(errorMessage = "Permiso jobs.quotation.share requerido.") }
                return@launch
            }
            runCatching { repository.recordShare(reservationId, channel, state.recipient.trim()) }
                .onSuccess {
                    _uiState.update { it.copy(successMessage = "Distribución registrada: $channel.") }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "No se pudo registrar distribución.") }
                }
        }
    }
}

