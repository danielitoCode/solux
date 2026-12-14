package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase

internal suspend fun requireAssignedEngineer(
    getSessionUser: GetSessionUserUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    reservationId: String
): User {
    val user = getSessionUser().getOrThrow()
        ?: throw IllegalAccessException("Sesión requerida.")
    if (!user.isActive || user.role != UserRole.ENGINEER) {
        throw IllegalAccessException("Solo Ingeniero responsable puede modificar este trabajo.")
    }
    val access = getWorkAccess(reservationId).getOrThrow()
    if (!access.canManageLabor(user.id)) {
        throw IllegalAccessException("Solo Ingeniero responsable asignado puede modificar este trabajo.")
    }
    return user
}
