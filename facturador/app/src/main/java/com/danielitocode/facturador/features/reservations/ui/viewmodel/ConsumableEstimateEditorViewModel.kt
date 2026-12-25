package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.exchange.domain.usecases.GetFreshExchangeUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationByIdUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.combinedEstimateTotal
import com.danielitocode.facturador.features.reservations.domain.entities.ForecastMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ForecastMaterialType
import com.danielitocode.facturador.features.reservations.domain.entities.isForecastUnitCompatible
import com.danielitocode.facturador.features.reservations.domain.entities.highestCostSupportProduct
import com.danielitocode.facturador.features.reservations.domain.entities.obsoleteGeneratedForecastEstimates
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationTechnicalSurvey
import com.danielitocode.facturador.features.reservations.data.repository.ReservationTechnicalSurveyRepository
import com.danielitocode.facturador.features.reservations.domain.usecases.GetJobMaterialsDataUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ObserveBusinessEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.RemoveConsumableEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ReplaceGeneratedForecastUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.RemoveCustomerProvidedMaterialUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SaveConsumableEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SaveCustomerProvidedMaterialUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID

data class ConsumableEstimateEditorState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val canRead: Boolean = false,
    val canEdit: Boolean = false,
    val canEditPrices: Boolean = false,
    val canGenerateForecast: Boolean = false,
    val canSaveSurvey: Boolean = false,
    val surveyPanels: String = "",
    val surveyBases: String = "",
    val surveyRoof: String = "",
    val surveyWelding: Boolean? = null,
    val surveyBeam: Boolean? = null,
    val surveyDirty: Boolean = false,
    val isSurveySaving: Boolean = false,
    val products: List<com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct> = emptyList(),
    val estimates: List<ConsumableEstimate> = emptyList(),
    val laborFinalAmount: BigDecimal = BigDecimal.ZERO,
    val usdCupRate: BigDecimal? = null,
    val exchangeRateAt: String? = null,
    val customerMaterials: List<CustomerProvidedMaterial> = emptyList(),
    val selectedProductId: String = "",
    val editingEstimateId: String? = null,
    val quantity: String = "1",
    val estimatedUnitCost: String = "0",
    val notes: String = "",
    val customerDescription: String = "",
    val customerQuantity: String = "1",
    val customerUnit: String = "u",
    val customerNotes: String = "",
    val linkedEstimateId: String = "",
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val estimatedTotal: BigDecimal
        get() = estimates.fold(BigDecimal.ZERO) { total, item -> total.add(item.estimatedTotalCost) }
    val combinedEstimatedTotal: BigDecimal
        get() = combinedEstimateTotal(laborFinalAmount, estimates)
}

class ConsumableEstimateEditorViewModel(
    private val reservationId: String,
    private val getMaterialsData: GetJobMaterialsDataUseCase,
    private val observeEstimate: ObserveBusinessEstimateUseCase,
    private val saveConsumable: SaveConsumableEstimateUseCase,
    private val replaceGeneratedForecastUseCase: ReplaceGeneratedForecastUseCase,
    private val removeConsumable: RemoveConsumableEstimateUseCase,
    private val saveCustomerMaterial: SaveCustomerProvidedMaterialUseCase,
    private val removeCustomerMaterial: RemoveCustomerProvidedMaterialUseCase,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val technicalSurveyRepository: ReservationTechnicalSurveyRepository,
    private val getFreshExchange: GetFreshExchangeUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(ConsumableEstimateEditorState())
    val uiState: StateFlow<ConsumableEstimateEditorState> = _uiState.asStateFlow()
    private var activeUserId: String? = null

    init {
        viewModelScope.launch {
            getFreshExchange().getOrNull()?.let { exchange ->
                _uiState.update { it.copy(
                    usdCupRate = BigDecimal.valueOf(exchange.usdReference.toDouble()),
                    exchangeRateAt = exchange.updatedAt
                ) }
            }
            val user = getSessionUser().getOrNull()
            val access = getWorkAccess(reservationId).getOrNull()
            val reservation = getReservation(reservationId).getOrNull()
            val canRead = user?.isActive == true
            val canEdit = user?.let {
                it.isActive &&
                    it.role == UserRole.ENGINEER &&
                    access?.canManageLabor(it.id) == true &&
                    (reservation?.status == ReservationStatus.PENDING || reservation?.status == ReservationStatus.CONFIRMED)
            } == true
            val canEditPrices = canEdit
            activeUserId = user?.id
            _uiState.update {
                it.copy(
                    canRead = canRead && hasJobActionPermission("jobs.read_team"),
                    canEdit = canEdit && hasJobActionPermission("jobs.budget.write") &&
                        hasJobActionPermission("jobs.forecast.write"),
                    canEditPrices = canEdit && hasJobActionPermission("jobs.budget.write") &&
                        hasJobActionPermission("jobs.forecast.write"),
                    canGenerateForecast = canEdit &&
                        hasJobActionPermission("jobs.budget.write") &&
                        hasJobActionPermission("jobs.forecast.write"),
                    canSaveSurvey = canEdit && hasJobActionPermission("jobs.budget.write") &&
                        hasJobActionPermission("jobs.forecast.write"),
                    errorMessage = when {
                        !canRead || !hasJobActionPermission("jobs.read_team") -> "Permiso jobs.read_team requerido."
                        !canEdit && reservation?.status == ReservationStatus.IN_PROGRESS ->
                            "Previsión inicial en solo lectura. Registra necesidades adicionales en consumos reales."
                        !canEdit -> "Previsión inicial editable únicamente por Ingeniero responsable en pending o confirmed."
                        else -> null
                    }
                )
            }
            if (!canRead || !hasJobActionPermission("jobs.read_team")) {
                _uiState.update { it.copy(isLoading = false) }
                return@launch
            }

            if (canEdit && hasJobActionPermission("jobs.budget.write") &&
                hasJobActionPermission("jobs.forecast.write")
            ) {
                getMaterialsData(reservationId)
                    .onSuccess { data ->
                        _uiState.update { it.copy(products = data.products.filter { product -> product.isActive }) }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(errorMessage = error.message ?: "Catálogo no disponible; puedes consultar previsiones guardadas.")
                        }
                    }
            }

            runCatching { technicalSurveyRepository.get(reservationId) }
                .onSuccess { survey ->
                    if (survey != null) {
                        _uiState.update {
                            it.copy(
                                surveyPanels = survey.panelCount.toString(),
                                surveyBases = survey.baseCount.toString(),
                                surveyRoof = survey.roofType,
                                surveyWelding = survey.weldingRequired,
                                surveyBeam = survey.supportBeam,
                                surveyDirty = false
                            )
                        }
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(errorMessage = error.message ?: "No se pudo cargar el levantamiento técnico.") }
                }

            observeEstimate(reservationId).collectLatest { estimate ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        estimates = estimate.consumables,
                        laborFinalAmount = estimate.labor?.finalAmount ?: BigDecimal.ZERO,
                        surveyPanels = estimate.labor?.panelCount?.toString().orEmpty(),
                        surveyBases = estimate.labor?.panelCount?.toString().orEmpty(),
                        surveyDirty = it.surveyDirty || estimate.labor == null || (estimate.labor.panelCount.let { count ->
                            it.surveyRoof.isBlank() || it.surveyPanels != count.toString()
                        }),
                        customerMaterials = estimate.customerProvidedMaterials
                    )
                }
            }
        }
    }

    fun onSurveyPanels(value: String) = updateSurvey { it.copy(surveyPanels = value.filter(Char::isDigit)) }
    fun onSurveyBases(value: String) = updateSurvey { it.copy(surveyBases = value.filter(Char::isDigit)) }
    fun onSurveyRoof(value: String) = updateSurvey { it.copy(surveyRoof = value, surveyBeam = if (value == "ZINC") null else false) }
    fun onSurveyWelding(value: Boolean) = updateSurvey { it.copy(surveyWelding = value) }
    fun onSurveyBeam(value: Boolean) = updateSurvey { it.copy(surveyBeam = value) }

    private fun updateSurvey(transform: (ConsumableEstimateEditorState) -> ConsumableEstimateEditorState) {
        if (!_uiState.value.canSaveSurvey) return
        _uiState.update { transform(it).copy(surveyDirty = true, errorMessage = null, successMessage = null) }
    }

    fun saveSurvey() {
        val state = _uiState.value
        val panels = state.surveyPanels.toIntOrNull()
        if (!state.canSaveSurvey || panels == null || panels <= 0 ||
            state.surveyRoof !in setOf("CONCRETE", "ZINC", "FIBERCEMENT", "OTHER") ||
            state.surveyWelding == null ||
            (state.surveyRoof == "ZINC" && state.surveyBeam == null)
        ) {
            _uiState.update { it.copy(errorMessage = "Completa datos válidos del levantamiento antes de guardar.") }
            return
        }
        viewModelScope.launch {
            if (!hasCurrentAccess("jobs.forecast.write")) {
                denyMutation()
                return@launch
            }
            _uiState.update { it.copy(isSurveySaving = true, errorMessage = null, successMessage = null) }
            val survey = ReservationTechnicalSurvey(
                reservationId = reservationId,
                panelCount = panels,
                baseCount = panels,
                roofType = state.surveyRoof,
                weldingRequired = state.surveyWelding,
                supportBeam = if (state.surveyRoof == "ZINC") state.surveyBeam else null
            )
            runCatching { technicalSurveyRepository.save(survey) }
                .onSuccess {
                    _uiState.update {
                        it.copy(isSurveySaving = false, surveyDirty = false,
                            successMessage = "Levantamiento técnico guardado. Reserva conserva su estado actual.")
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isSurveySaving = false,
                        errorMessage = error.message ?: "No se pudo guardar el levantamiento técnico.") }
                }
        }
    }

    fun onProductSelected(productId: String) {
        val product = _uiState.value.products.find { it.id == productId } ?: return
        _uiState.update {
            it.copy(
                selectedProductId = productId,
                estimatedUnitCost = if (it.canEditPrices || it.editingEstimateId == null) {
                    BigDecimal.valueOf(product.forecastReferencePrice).toPlainString()
                } else {
                    it.estimatedUnitCost
                },
                errorMessage = null,
                successMessage = null
            )
        }
    }

    fun onQuantityChange(value: String) = updateInput { it.copy(quantity = value) }
    fun onUnitCostChange(value: String) {
        if (_uiState.value.canEditPrices) updateInput { it.copy(estimatedUnitCost = value) }
    }
    fun onNotesChange(value: String) {
        if (_uiState.value.canEditPrices) updateInput { it.copy(notes = value) }
    }

    fun editEstimate(estimateId: String) {
        val estimate = _uiState.value.estimates.find { it.id == estimateId } ?: return
        _uiState.update {
            it.copy(
                selectedProductId = estimate.productId.orEmpty(),
                editingEstimateId = estimate.id,
                quantity = estimate.quantity.toPlainString(),
                estimatedUnitCost = estimate.estimatedUnitCost.toPlainString(),
                notes = estimate.notes,
                errorMessage = null,
                successMessage = null
            )
        }
    }

    fun cancelEstimateEdit() {
        _uiState.update {
            it.copy(
                selectedProductId = "",
                editingEstimateId = null,
                quantity = "1",
                estimatedUnitCost = "0",
                notes = "",
                errorMessage = null
            )
        }
    }

    fun saveEstimate() {
        val state = _uiState.value
        val quantity = state.quantity.toDecimalOrNull()
        val previous = state.editingEstimateId?.let { id -> state.estimates.find { it.id == id } }
        val product = state.products.find { it.id == state.selectedProductId }
        if (quantity == null || quantity <= BigDecimal.ZERO) {
            _uiState.update { it.copy(errorMessage = "Cantidad debe ser mayor que cero.") }
            return
        }
        if (product == null && previous == null) {
            _uiState.update { it.copy(errorMessage = "Selecciona un consumible del catálogo.") }
            return
        }
        val unitCost = when {
            state.canEditPrices -> state.estimatedUnitCost.toDecimalOrNull()
            previous != null -> previous.estimatedUnitCost
            product != null -> BigDecimal.valueOf(product.defaultCost)
            else -> null
        }
        if (unitCost == null || unitCost < BigDecimal.ZERO) {
            _uiState.update { it.copy(errorMessage = "Costo estimado inválido.") }
            return
        }
        val estimate = runCatching {
            ConsumableEstimate(
                id = previous?.id ?: UUID.randomUUID().toString(),
                reservationId = reservationId,
                productId = product?.id ?: previous?.productId,
                description = product?.name ?: previous?.description.orEmpty(),
                quantity = quantity,
                unit = product?.unit ?: previous?.unit.orEmpty(),
                estimatedUnitCost = unitCost,
                notes = if (state.canEditPrices) state.notes.trim() else previous?.notes.orEmpty()
            )
        }.getOrElse { error ->
            _uiState.update { it.copy(errorMessage = error.message ?: "Previsión inválida.") }
            return
        }

        viewModelScope.launch {
            if (!hasCurrentAccess()) {
                denyMutation()
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            saveConsumable(estimate)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            successMessage = "Previsión guardada. No registra consumo real ni genera cargo."
                        )
                    }
                    cancelEstimateEdit()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = error.message ?: "No se pudo guardar la previsión.")
                    }
                }
        }
    }

    fun replaceGeneratedForecast(materials: List<Pair<ForecastMaterial, String>>) {
        val state = _uiState.value
        if (!state.canGenerateForecast || materials.map { it.first.type }.distinct().size != materials.size) {
            _uiState.update { it.copy(errorMessage = "Previsión inválida o permisos insuficientes.") }
            return
        }
        if (materials.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Calcula una previsión antes de guardar.") }
            return
        }
        val existingAutomatic = state.estimates.filter { it.notes.contains("auto_forecast:") }
        val prepared = mutableListOf<ConsumableEstimate>()
        for ((material, productId) in materials) {
            val selected = state.products.firstOrNull { it.id == productId && it.isActive }
            if (selected == null) {
                _uiState.update { it.copy(errorMessage = "Selecciona un producto activo para cada línea prevista.") }
                return
            }
            val product = if (material.type == ForecastMaterialType.SUPPORT) {
                val highest = highestCostSupportProduct(state.products)
                if (highest != null && highest.id != selected.id) {
                    _uiState.update { it.copy(errorMessage = "Soporte debe usar producto activo de mayor coste unitario.") }
                    return
                }
                highest ?: selected
            } else selected
            if (!isForecastUnitCompatible(material.unit, product.unit)) {
                _uiState.update { it.copy(errorMessage = "La unidad del producto de catálogo no coincide con la unidad prevista.") }
                return
            }
            val marker = "auto_forecast:${material.type.name}"
            val previous = existingAutomatic.firstOrNull { it.notes.contains(marker) }
            val description = when (material.type) {
                ForecastMaterialType.EXPANSER -> "Expansores de presión"
                ForecastMaterialType.PANEL_SCREW -> "Tornillos de panel"
                ForecastMaterialType.BASE_SCREW -> "Tornillos de bases"
                ForecastMaterialType.SUPPORT -> "Material de soporte"
                ForecastMaterialType.CUTTING_DISC -> "Discos de corte"
            }
            val estimate = runCatching {
                ConsumableEstimate(
                    id = previous?.id ?: UUID.randomUUID().toString(),
                    reservationId = reservationId,
                    productId = product.id,
                    description = description,
                    quantity = material.quantity,
                    unit = material.unit,
                    estimatedUnitCost = BigDecimal.valueOf(product.defaultCost),
                    notes = "$marker · Previsión automática · coste de catálogo al generar"
                )
            }.getOrElse { error ->
                _uiState.update { it.copy(errorMessage = error.message ?: "Material previsto inválido.") }
                return
            }
            prepared += estimate
        }
        viewModelScope.launch {
            val currentReservation = getReservation(reservationId).getOrNull()
            if (!hasCurrentAccess("jobs.forecast.write") || !_uiState.value.canGenerateForecast ||
                currentReservation?.status !in setOf(ReservationStatus.PENDING, ReservationStatus.CONFIRMED)
            ) {
                _uiState.update { it.copy(isSaving = false, errorMessage = "La previsión inicial solo puede modificarse en trabajos pending o confirmed por el Ingeniero responsable.") }
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            val obsoleteIds = obsoleteGeneratedForecastEstimates(existingAutomatic, prepared).map { it.id }
            replaceGeneratedForecastUseCase(reservationId, prepared, obsoleteIds)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            successMessage = "Previsión completa actualizada de forma atómica. Líneas obsoletas retiradas; líneas manuales y aportes del cliente conservados."
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "No se pudo reemplazar la previsión. No se aplicaron cambios parciales."
                        )
                    }
                }
        }
    }

    fun removeEstimate(estimateId: String) {
        viewModelScope.launch {
            if (!hasCurrentAccess()) {
                denyMutation()
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            removeConsumable(reservationId, estimateId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            successMessage = "Previsión eliminada. Aportes del cliente se conservan."
                        )
                    }
                    if (_uiState.value.editingEstimateId == estimateId) cancelEstimateEdit()
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = error.message ?: "No se pudo eliminar.") }
                }
        }
    }

    fun onCustomerDescriptionChange(value: String) = updateInput { it.copy(customerDescription = value) }
    fun onCustomerQuantityChange(value: String) = updateInput { it.copy(customerQuantity = value) }
    fun onCustomerUnitChange(value: String) = updateInput { it.copy(customerUnit = value) }
    fun onCustomerNotesChange(value: String) = updateInput { it.copy(customerNotes = value) }

    fun onLinkedEstimateSelected(estimateId: String) {
        val estimate = _uiState.value.estimates.find { it.id == estimateId }
        _uiState.update {
            it.copy(
                linkedEstimateId = estimateId,
                customerDescription = estimate?.description ?: it.customerDescription,
                customerUnit = estimate?.unit ?: it.customerUnit,
                errorMessage = null
            )
        }
    }

    fun saveCustomerMaterial() {
        val state = _uiState.value
        val description = state.customerDescription.trim()
        val quantity = state.customerQuantity.toDecimalOrNull()
        val unit = state.customerUnit.trim()
        val estimate = state.estimates.find { it.id == state.linkedEstimateId }
        if (description.isBlank() || quantity == null || quantity <= BigDecimal.ZERO || unit.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Revisa descripción, cantidad y unidad del material aportado.") }
            return
        }
        viewModelScope.launch {
            if (!hasCurrentAccess("jobs.forecast.write")) {
                denyMutation()
                return@launch
            }
            val userId = activeUserId
            if (userId.isNullOrBlank()) {
                denyMutation()
                return@launch
            }
            val material = runCatching {
                CustomerProvidedMaterial(
                    id = UUID.randomUUID().toString(),
                    reservationId = reservationId,
                    consumableEstimateId = estimate?.id,
                    productId = estimate?.productId,
                    description = description,
                    quantity = quantity,
                    unit = unit,
                    recordedBy = userId,
                    notes = state.customerNotes.trim()
                )
            }.getOrElse { error ->
                _uiState.update { it.copy(errorMessage = error.message ?: "Material aportado inválido.") }
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            saveCustomerMaterial(material)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            customerDescription = "",
                            customerQuantity = "1",
                            customerUnit = "u",
                            customerNotes = "",
                            linkedEstimateId = "",
                            successMessage = "Material del cliente registrado; no genera coste Solux."
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = error.message ?: "No se pudo registrar el aporte.") }
                }
        }
    }

    fun removeCustomerMaterial(materialId: String) {
        viewModelScope.launch {
            if (!hasCurrentAccess("jobs.forecast.write")) {
                denyMutation()
                return@launch
            }
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            removeCustomerMaterial(reservationId, materialId)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false, successMessage = "Aporte del cliente eliminado.") }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = error.message ?: "No se pudo eliminar el aporte.") }
                }
        }
    }

    private suspend fun hasCurrentAccess(actionKey: String = "jobs.forecast.write"): Boolean {
        val user = getSessionUser().getOrNull() ?: return false
        if (!user.isActive || user.role != UserRole.ENGINEER) return false
        if (!hasJobActionPermission(actionKey) ||
            !hasJobActionPermission("jobs.budget.write")
        ) return false
        val access = getWorkAccess(reservationId).getOrNull() ?: return false
        val reservation = getReservation(reservationId).getOrNull() ?: return false
        if (reservation.status !in setOf(ReservationStatus.PENDING, ReservationStatus.CONFIRMED)) return false
        activeUserId = user.id
        return access.canManageLabor(user.id)
    }

    private fun denyMutation() {
        _uiState.update {
            it.copy(isSaving = false, errorMessage = "Permiso revocado o trabajo sin asignación vigente.")
        }
    }

    private fun updateInput(transform: (ConsumableEstimateEditorState) -> ConsumableEstimateEditorState) {
        _uiState.update { transform(it).copy(errorMessage = null, successMessage = null) }
    }

    private fun String.toDecimalOrNull(): BigDecimal? =
        trim().replace(',', '.').takeIf { it.isNotEmpty() }
            ?.let { runCatching { BigDecimal(it) }.getOrNull() }
}
