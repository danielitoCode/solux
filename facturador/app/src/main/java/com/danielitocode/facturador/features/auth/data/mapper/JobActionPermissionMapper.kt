package com.danielitocode.facturador.features.auth.data.mapper

import com.danielitocode.facturador.features.auth.data.dto.JobActionPermissionDto
import com.danielitocode.facturador.features.auth.domain.entities.JobActionGrant

internal fun JobActionPermissionDto.toDomainOrNull(
    nowEpochMillis: Long = System.currentTimeMillis()
): JobActionGrant? {
    if (revokedAt != null) return null
    val key = actionKey.takeIf { it.startsWith("jobs.") && it.length > 5 } ?: return null
    return JobActionGrant(key, expiresAt).takeIf { it.isValidAt(nowEpochMillis) }
}
