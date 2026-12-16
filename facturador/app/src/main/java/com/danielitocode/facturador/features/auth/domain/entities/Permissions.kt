package com.danielitocode.facturador.features.auth.domain.entities

/**
 * Módulos controlados por permisos por usuario.
 * Alineado con FeatureKey del backoffice web (+ features operativas de la app).
 */
enum class FeatureKey {
    DASHBOARD,
    RESERVATIONS,
    SUPPORT,
    MESSAGES,
    CATALOG,
    CONSUMABLES,
    INVENTORY,
    FINANCE,
    PRESENTATION,
    TEAM,
    PROJECTS,
    USERS;

    companion object {
        val ALL: List<FeatureKey> = entries

        fun fromRaw(value: String): FeatureKey? =
            entries.find { it.name.equals(value, ignoreCase = true) }
    }
}

enum class FeatureAccess {
    READ,
    WRITE
}

data class UserPermissionGrant(
    val featureKey: FeatureKey,
    val canRead: Boolean,
    val canWrite: Boolean,
    val expiresAt: String? = null
) {
    fun isExpired(nowIso: String? = null): Boolean {
        // expiresAt null = never expires. Comparison left to data layer if clock needed.
        return false
    }

    fun allows(access: FeatureAccess): Boolean = when (access) {
        FeatureAccess.READ -> canRead
        FeatureAccess.WRITE -> canWrite
    }
}


/** Grant persistente para una acción jobs.*. */
data class JobActionGrant(
    val actionKey: String,
    val expiresAt: String? = null
)
