package com.danielitocode.facturador.features.auth.data.mapper

import com.danielitocode.facturador.features.auth.data.dto.JobActionPermissionDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class JobActionPermissionMapperTest {

    private val now = Instant.parse("2026-12-18T12:00:00Z").toEpochMilli()

    @Test
    fun mapsActiveGrantWithoutExpiry() {
        val grant = JobActionPermissionDto(actionKey = "jobs.read_team")
            .toDomainOrNull(now)

        assertEquals("jobs.read_team", grant?.actionKey)
    }

    @Test
    fun rejectsRevokedGrant() {
        val grant = JobActionPermissionDto(
            actionKey = "jobs.close",
            revokedAt = "2026-12-18T11:00:00Z"
        ).toDomainOrNull(now)

        assertNull(grant)
    }

    @Test
    fun rejectsExpiredGrant() {
        val grant = JobActionPermissionDto(
            actionKey = "jobs.close",
            expiresAt = "2026-12-18T11:59:59Z"
        ).toDomainOrNull(now)

        assertNull(grant)
    }

    @Test
    fun rejectsMalformedExpiryAndNonJobKeys() {
        assertNull(
            JobActionPermissionDto(
                actionKey = "jobs.close",
                expiresAt = "invalid"
            ).toDomainOrNull(now)
        )
        assertNull(
            JobActionPermissionDto(actionKey = "finance.write").toDomainOrNull(now)
        )
    }
}
