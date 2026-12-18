package com.danielitocode.facturador.features.finance.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.finance.domain.usecases.GetChargePaymentsUseCase
import com.danielitocode.facturador.features.finance.domain.usecases.GetCustomerChargeUseCase
import com.danielitocode.facturador.features.finance.domain.usecases.RecordCustomerPaymentUseCase
import com.danielitocode.facturador.features.finance.ui.model.ChargeDetailUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChargeDetailViewModel(
    private val chargeId: String,
    private val getCharge: GetCustomerChargeUseCase,
    private val getPayments: GetChargePaymentsUseCase,
    private val recordPayment: RecordCustomerPaymentUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChargeDetailUiState())
    val uiState: StateFlow<ChargeDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val chargeResult = getCharge(chargeId)
            val paymentsResult = getPayments(chargeId)

            chargeResult
                .onSuccess { charge ->
                    val payments = paymentsResult.getOrDefault(emptyList())
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            charge = charge,
                            payments = payments,
                            paymentAmount = if (charge.outstanding > 0) {
                                charge.outstanding.toString()
                            } else {
                                ""
                            },
                            errorMessage = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "No se pudo cargar el cargo"
                        )
                    }
                }
        }
    }

    fun onPaymentAmountChange(value: String) {
        _uiState.update { it.copy(paymentAmount = value, errorMessage = null, successMessage = null) }
    }

    fun onPaymentDescriptionChange(value: String) {
        _uiState.update { it.copy(paymentDescription = value) }
    }

    fun onDocumentReferenceChange(value: String) {
        _uiState.update { it.copy(documentReference = value) }
    }

    fun submitPayment() {
        val state = _uiState.value
        val amount = state.paymentAmount.toDoubleOrNull() ?: return
        val charge = state.charge ?: return
        if (amount > charge.outstanding + 0.001) {
            _uiState.update {
                it.copy(errorMessage = "El cobro supera el saldo pendiente")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            recordPayment(
                chargeOperationId = chargeId,
                amount = amount,
                description = state.paymentDescription,
                documentReference = state.documentReference.ifBlank { null }
            ).onSuccess { write ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        successMessage = write.message(
                            synced = "Cobro registrado",
                            queuedMsg = "Cobro guardado en el dispositivo. Se sincronizará al tener red."
                        ),
                        paymentDescription = "Cobro de cliente",
                        documentReference = ""
                    )
                }
                if (!write.queued) load()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = error.message ?: "No se pudo registrar el cobro"
                    )
                }
            }
        }
    }
}
