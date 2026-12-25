package com.danielitocode.facturador.infrastructure.ui.navigation

import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.usecases.HasFeatureUseCase

/**
 * Feature del BO web requerida para cada tab operativo.
 * Account no exige permiso (siempre disponible para logout).
 */
fun AppDestination.TopLevel.requiredFeature(): FeatureKey? = when (this) {
    AppDestination.TopLevel.Jobs -> FeatureKey.RESERVATIONS
    AppDestination.TopLevel.Finance -> FeatureKey.FINANCE
    AppDestination.TopLevel.Projects -> FeatureKey.PROJECTS
    AppDestination.TopLevel.Catalog -> FeatureKey.CATALOG
    AppDestination.TopLevel.Consumables -> FeatureKey.CONSUMABLES
    AppDestination.TopLevel.Account -> null
}

fun HasFeatureUseCase.allowedTopLevels(
    access: FeatureAccess = FeatureAccess.READ
): List<AppDestination.TopLevel> {
    return TopLevelDestinations.filter { dest ->
        val feature = dest.requiredFeature() ?: return@filter true
        invoke(feature, access)
    }
}

fun HasFeatureUseCase.canOpen(
    destination: AppDestination.TopLevel,
    access: FeatureAccess = FeatureAccess.READ
): Boolean {
    val feature = destination.requiredFeature() ?: return true
    return invoke(feature, access)
}
