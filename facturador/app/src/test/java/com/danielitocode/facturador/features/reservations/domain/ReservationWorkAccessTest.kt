package com.danielitocode.facturador.features.reservations.domain

import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationWorkAccess
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReservationWorkAccessTest {

    @Test
    fun onlyAssignedEngineerCanManageLaborWhileReservationIsOperational() {
        val access = access(status = ReservationStatus.PENDING)

        assertTrue(access.canManageLabor("engineer-1"))
        assertFalse(access.canManageLabor("engineer-2"))
        assertFalse(access.canManageLabor("operator-1"))
    }

    @Test
    fun assignedOperatorCanEditRealConsumptionOnlyInProgress() {
        val pending = access(status = ReservationStatus.PENDING)
        val inProgress = access(status = ReservationStatus.IN_PROGRESS)

        assertFalse(pending.canEditConsumables("operator-1"))
        assertTrue(inProgress.canEditConsumables("operator-1"))
        assertFalse(inProgress.canEditConsumables("operator-2"))
        assertFalse(inProgress.canEditConsumables("engineer-1"))
    }

    @Test
    fun reassignmentImmediatelyTransfersEngineerMutationAccess() {
        val before = ReservationWorkAccess(
            engineerId = "engineer-old",
            activeOperatorIds = emptySet(),
            reservationStatus = ReservationStatus.CONFIRMED
        )
        val after = before.copy(engineerId = "engineer-new")

        assertTrue(before.canManageLabor("engineer-old"))
        assertFalse(before.canManageLabor("engineer-new"))
        assertFalse(after.canManageLabor("engineer-old"))
        assertTrue(after.canManageLabor("engineer-new"))
    }

    @Test
    fun operatorAssignmentAndRemovalAreEvaluatedFromCurrentMembership() {
        val assigned = ReservationWorkAccess(
            engineerId = "engineer-1",
            activeOperatorIds = setOf("operator-current"),
            reservationStatus = ReservationStatus.IN_PROGRESS
        )
        val removed = assigned.copy(activeOperatorIds = emptySet())
        val replaced = assigned.copy(activeOperatorIds = setOf("operator-replacement"))

        assertTrue(assigned.canEditConsumables("operator-current"))
        assertFalse(removed.canEditConsumables("operator-current"))
        assertFalse(replaced.canEditConsumables("operator-current"))
        assertTrue(replaced.canEditConsumables("operator-replacement"))
    }

    @Test
    fun removedOperatorLosesConsumptionAccess() {
        val access = ReservationWorkAccess(
            engineerId = "engineer-1",
            activeOperatorIds = emptySet(),
            reservationStatus = ReservationStatus.IN_PROGRESS
        )

        assertFalse(access.canEditConsumables("operator-1"))
    }

    @Test
    fun unknownReservationStatusFailsClosed() {
        val access = access(status = ReservationStatus.fromDb("future_status"))

        assertFalse(access.canManageLabor("engineer-1"))
        assertFalse(access.canEditConsumables("operator-1"))
    }

    @Test
    fun terminalReservationBlocksEngineerAndOperatorMutations() {
        listOf(ReservationStatus.COMPLETED, ReservationStatus.CANCELLED).forEach { status ->
            val access = access(status = status)

            assertFalse(access.canManageLabor("engineer-1"))
            assertFalse(access.canEditConsumables("operator-1"))
        }
    }

    private fun access(status: ReservationStatus) = ReservationWorkAccess(
        engineerId = "engineer-1",
        activeOperatorIds = setOf("operator-1"),
        reservationStatus = status
    )
}
