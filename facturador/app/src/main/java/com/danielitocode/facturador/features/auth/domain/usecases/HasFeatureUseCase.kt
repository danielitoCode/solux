package com.danielitocode.facturador.features.auth.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository

class HasFeatureUseCase(
    private val repository: AuthRepository
) {
    operator fun invoke(
        feature: FeatureKey,
        access: FeatureAccess = FeatureAccess.READ
    ): Boolean = repository.hasFeature(feature, access)
}
