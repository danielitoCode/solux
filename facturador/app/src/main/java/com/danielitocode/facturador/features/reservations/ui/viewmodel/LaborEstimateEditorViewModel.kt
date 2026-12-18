package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.calculation.LaborPricingCalculator
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import com.danielitocode.facturador.features.reservations.domain.usecases.ObserveBusinessEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SaveLaborEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID

data class LaborEstimateEditorState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val canEdit: Boolean = false,
    val panelCount: String = "0",
    val roofPercent: String = "0",
    val backupPowerKw: String = "",
    val groundingRequired: Boolean = false,
    val discountAmount: String = "0",
    val breakdown: LaborPricingCalculator.Breakdown? = null,
    val calculatedCost: BigDecimal? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val belowMinimumLaborPrice: Boolean
        get() = calculatedCost?.let { cost -> breakdown?.isBelowMinimumLaborPrice(cost) } == true
}

class LaborEstimateEditorViewModel(
    private val reservationId: String,
    private val observeEstimate: ObserveBusinessEstimateUseCase,
    private val saveLaborEstimate: SaveLaborEstimateUseCase,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(LaborEstimateEditorState())
    val uiState: StateFlow<LaborEstimateEditorState> = _uiState.asStateFlow()
    private var savedEstimate: LaborEstimate? = null

    init {
        viewModelScope.launch {
            val user = getSessionUser().getOrNull()
            val access = getWorkAccess(reservationId).getOrNull()
            val canEdit = user?.let {
                it.isActive && it.role == com.danielitocode.facturador.features.auth.domain.entities.UserRole.ENGINEER &&
                    access?.canManageLabor(it.id) == true &&
                    hasJobActionPermission("jobs.labor.write") &&
                    hasJobActionPermission("jobs.budget.write")
            } == true
            _uiState.update { it.copy(canEdit = canEdit) }
            observeEstimate(reservationId).collectLatest { estimate ->
                savedEstimate = estimate.labor
                val labor = estimate.labor
                if (labor != null) {
                    _uiState.update {
                        it.copy(
                            panelCount = labor.panelCount.toString(),
                            roofPercent = labor.roofAdjustmentPercent.toPlainString(),
                            backupPowerKw = labor.backupInstallationPowerKw?.toPlainString().orEmpty(),
                            groundingRequired = labor.groundingAmount > BigDecimal.ZERO,
                            discountAmount = labor.discountAmount.toPlainString(),
                            calculatedCost = labor.calculatedCost.takeIf { it > BigDecimal.ZERO },
                            isLoading = false
                        )
                    }
                } else {
                    _uiState.update { it.copy(calculatedCost = null, isLoading = false) }
                }
                recalculate()
            }
        }
    }

    fun onPanelCount(value: String) = updateInput { it.copy(panelCount = value) }
    fun onRoofPercent(value: String) = updateInput { it.copy(roofPercent = value) }
    fun onBackupPower(value: String) = updateInput { it.copy(backupPowerKw = value) }
    fun onGroundingRequired(value: Boolean) = updateInput { it.copy(groundingRequired = value) }
    fun onDiscountAmount(value: String) = updateInput { it.copy(discountAmount = value) }

    private fun updateInput(transform: (LaborEstimateEditorState) -> LaborEstimateEditorState) {
        _uiState.update { transform(it).copy(errorMessage = null, successMessage = null) }
        recalculate()
    }

    private fun recalculate() {
        val state = _uiState.value
        val panelCount = state.panelCount.toIntOrNull()
        val roof = state.roofPercent.toDecimalOrNull()
        val backup = if (state.backupPowerKw.isBlank()) null else state.backupPowerKw.toDecimalOrNull()
        val discount = state.discountAmount.toDecimalOrNull()
        if (panelCount == null || roof == null || discount == null ||
            (state.backupPowerKw.isNotBlank() && backup == null)
        ) {
            _uiState.update { it.copy(breakdown = null) }
            return
        }
        runCatching {
            LaborPricingCalculator.calculate(
                panelCount = panelCount,
                roofAdjustmentPercent = roof,
                backupInstallationPowerKw = backup,
                groundingRequired = state.groundingRequired,
                discountAmount = discount
            )
        }.onSuccess { breakdown ->
            _uiState.update { it.copy(breakdown = breakdown, errorMessage = null) }
        }.onFailure { error ->
            _uiState.update {
                it.copy(breakdown = null, errorMessage = error.message ?: "Revisa los datos de mano de obra.")
            }
        }
    }

    fun save() {
        val state = _uiState.value
        val breakdown = state.breakdown ?: run {
            _uiState.update { it.copy(errorMessage = "Revisa los datos antes de guardar.") }
            return
        }
        viewModelScope.launch {
            val user = getSessionUser().getOrNull()
            val access = getWorkAccess(reservationId).getOrNull()
            if (user == null || !user.isActive ||
                user.role != com.danielitocode.facturador.features.auth.domain.entities.UserRole.ENGINEER ||
                access?.canManageLabor(user.id) != true ||
                !hasJobActionPermission("jobs.labor.write") ||
                !hasJobActionPermission("jobs.budget.write")
            ) {
                _uiState.update { it.copy(errorMessage = "Ingeniero responsable sin grants jobs.labor.write y jobs.budget.write.") }
                return@launch
            }
            val previous = savedEstimate
            val estimate = runCatching {
                LaborEstimate(
                    id = previous?.id ?: UUID.randomUUID().toString(),
                    reservationId = reservationId,
                    panelCount = breakdown.panelCount,
                    panelInstallationAmount = breakdown.panelInstallationAmount,
                    baseInstallationAmount = breakdown.baseInstallationAmount,
                    roofAdjustmentPercent = breakdown.roofAdjustmentPercent,
                    roofAdjustmentAmount = breakdown.roofAdjustmentAmount,
                    backupInstallationPowerKw = breakdown.backupInstallationPowerKw,
                    backupInstallationAmount = breakdown.backupInstallationAmount,
                    groundingAmount = breakdown.groundingAmount,
                    // Coste interno no se infiere: conservar valor previo o dejarlo sin evaluar (0).
                    calculatedCost = previous?.calculatedCost ?: BigDecimal.ZERO,
                    originalAmount = breakdown.originalAmount,
                    discountAmount = breakdown.discountAmount,
                    finalAmount = breakdown.finalAmount,
                    policyVersion = previous?.policyVersion ?: POLICY_VERSION,
                    createdBy = previous?.createdBy ?: user.id
                )
            }.getOrElse { error ->
                _uiState.update { it.copy(errorMessage = error.message ?: "Presupuesto inválido.") }
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            saveLaborEstimate(estimate)
                .onSuccess {
                    savedEstimate = estimate
                    _uiState.update { it.copy(isSaving = false, successMessage = "Mano de obra guardada. Sincronización pendiente si no hay conexión.") }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = error.message ?: "No se pudo guardar la mano de obra.") }
                }
        }
    }

    private fun String.toDecimalOrNull(): BigDecimal? =
        trim().replace(',', '.').takeIf { it.isNotEmpty() }?.let { runCatching { BigDecimal(it) }.getOrNull() }

    private companion object {
        const val POLICY_VERSION = "labor-pricing-v1"
    }
}
