package com.danielitocode.facturador.features.auth.data.mapper

import com.danielitocode.facturador.features.auth.data.dto.ProfileDto
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProfileMapperTest {

    @Test
    fun mapsAdminWithoutOperationalRole() {
        assertEquals(UserRole.ADMIN, profile(role = "admin").toDomain().role)
    }

    @Test
    fun mapsEngineerOperationalRole() {
        assertEquals(
            UserRole.ENGINEER,
            profile(role = "sales", operationalRole = "engineer").toDomain().role
        )
    }

    @Test
    fun mapsOperatorOperationalRole() {
        assertEquals(
            UserRole.OPERATOR,
            profile(role = "support", operationalRole = "operator").toDomain().role
        )
    }

    @Test
    fun rejectsLegacyBackofficeProfileWithoutOperationalRole() {
        assertThrows(IllegalStateException::class.java) {
            profile(role = "sales").toDomain()
        }
        assertThrows(IllegalStateException::class.java) {
            profile(role = "support").toDomain()
        }
    }

    private fun profile(
        role: String,
        operationalRole: String? = null
    ) = ProfileDto(
        id = "user-id",
        email = "user@example.com",
        fullName = "Test User",
        role = role,
        operationalRole = operationalRole,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    )
}
