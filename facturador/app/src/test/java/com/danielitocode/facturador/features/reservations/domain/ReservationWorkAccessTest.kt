package com.danielitocode.facturador.features.reservations.domain

import com.danielitocode.facturador.features.reservations.domain.entities.ReservationWorkAccess
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReservationWorkAccessTest {

    @Test
    fun engineerCanEditLaborAndConsumablesOnlyWhenAssigned() {
        val access = ReservationWorkAccess(
            engineerId = "engineer-1",
            activeOperatorIds = setOf("operator-1")
        )

        assertTrue(access.canManageLabor("engineer-1"))
        assertTrue(access.canEditConsumables("engineer-1"))
        assertFalse(access.canManageLabor("engineer-2"))
        assertFalse(access.canEditConsumables("engineer-2"))
    }

    @Test
    fun assignedOperatorCanEditConsumablesButNotLabor() {
        val access = ReservationWorkAccess(
            engineerId = "engineer-1",
            activeOperatorIds = setOf("operator-1")
        )

        assertTrue(access.canEditConsumables("operator-1"))
        assertFalse(access.canManageLabor("operator-1"))
        assertFalse(access.canEditConsumables("operator-2"))
    }

    @Test
    fun removedOperatorLosesAccess() {
        val access = ReservationWorkAccess(
            engineerId = "engineer-1",
            activeOperatorIds = emptySet()
        )

        assertFalse(access.canEditConsumables("operator-1"))
    }
}
