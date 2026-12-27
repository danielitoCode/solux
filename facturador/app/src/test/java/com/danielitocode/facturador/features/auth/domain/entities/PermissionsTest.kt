package com.danielitocode.facturador.features.auth.domain.entities

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionsTest {

    @Test
    fun featureGrantExpiresAtOrBeforeCurrentTime() {
        val now = "2026-12-18T12:00:00Z"
        val expired = UserPermissionGrant(
            featureKey = FeatureKey.RESERVATIONS,
            canRead = true,
            canWrite = true,
            expiresAt = "2026-12-18T11:59:59Z"
        )
        val boundary = expired.copy(expiresAt = now)
        val active = expired.copy(expiresAt = "2026-12-18T12:00:01Z")

        assertTrue(expired.isExpired(now))
        assertTrue(boundary.isExpired(now))
        assertFalse(active.isExpired(now))
    }

    @Test
    fun featureGrantWithoutExpiryRemainsValid() {
        val grant = UserPermissionGrant(
            featureKey = FeatureKey.RESERVATIONS,
            canRead = true,
            canWrite = false
        )

        assertFalse(grant.isExpired("2026-12-18T12:00:00Z"))
    }

    @Test
    fun malformedFeatureGrantExpiryFailsClosed() {
        val grant = UserPermissionGrant(
            featureKey = FeatureKey.RESERVATIONS,
            canRead = true,
            canWrite = true,
            expiresAt = "not-a-timestamp"
        )

        assertTrue(grant.isExpired("2026-12-18T12:00:00Z"))
    }

    @Test
    fun actionGrantExpiresAtBoundary() {
        val now = java.time.Instant.parse("2026-12-18T12:00:00Z").toEpochMilli()
        val expired = JobActionGrant("jobs.close", "2026-12-18T11:59:59Z")
        val boundary = JobActionGrant("jobs.close", "2026-12-18T12:00:00Z")
        val active = JobActionGrant("jobs.close", "2026-12-18T12:00:01Z")

        assertFalse(expired.isValidAt(now))
        assertFalse(boundary.isValidAt(now))
        assertTrue(active.isValidAt(now))
        assertTrue(JobActionGrant("jobs.read_team").isValidAt(now))
    }
}
