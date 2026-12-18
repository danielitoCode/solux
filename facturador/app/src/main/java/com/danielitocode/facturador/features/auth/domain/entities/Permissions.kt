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
        val expiry = expiresAt ?: return false
        return runCatching {
            val now = nowIso?.let { java.time.Instant.parse(it) } ?: java.time.Instant.now()
            !java.time.Instant.parse(expiry).isAfter(now)
        }.getOrDefault(true)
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
) {
    fun isValidAt(nowEpochMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAt?.let { expiry ->
            runCatching { java.time.Instant.parse(expiry).toEpochMilli() > nowEpochMillis }
                .getOrDefault(false)
        } ?: true
}
