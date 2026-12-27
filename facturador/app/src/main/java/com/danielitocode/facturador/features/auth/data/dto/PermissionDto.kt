package com.danielitocode.facturador.features.auth.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PermissionDto(
    @SerialName("feature_key") val featureKey: String,
    @SerialName("can_read") val canRead: Boolean = false,
    @SerialName("can_write") val canWrite: Boolean = false,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("revoked_at") val revokedAt: String? = null
)
