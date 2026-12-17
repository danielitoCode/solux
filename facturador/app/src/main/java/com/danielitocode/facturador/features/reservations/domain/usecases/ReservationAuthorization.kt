package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase

internal suspend fun requireActiveUser(getSessionUser: GetSessionUserUseCase): User =
    getSessionUser().getOrThrow()
        ?.takeIf { it.isActive }
        ?: throw IllegalAccessException("Sesión activa requerida.")

internal suspend fun requireAssignedEngineer(
    getSessionUser: GetSessionUserUseCase,
    hasJobActionPermission: HasJobActionPermissionUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    reservationId: String,
    actionKey: String
): User {
    val user = requireActiveUser(getSessionUser)
    if (user.role != UserRole.ENGINEER) {
        throw IllegalAccessException("Solo Ingeniero responsable puede ejecutar esta acción.")
    }
    if (!hasJobActionPermission(actionKey)) {
        throw IllegalAccessException("Permiso $actionKey requerido.")
    }
    val access = getWorkAccess(reservationId).getOrThrow()
    if (!access.canManageLabor(user.id)) {
        throw IllegalAccessException("Solo Ingeniero responsable asignado puede ejecutar esta acción.")
    }
    return user
}

internal suspend fun requireConsumableEditor(
    getSessionUser: GetSessionUserUseCase,
    hasJobActionPermission: HasJobActionPermissionUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    reservationId: String,
    actionKey: String = "jobs.consumption.write"
): User {
    val user = requireActiveUser(getSessionUser)
    if (user.role != UserRole.OPERATOR) {
        throw IllegalAccessException("Solo Operador asignado puede modificar consumo real.")
    }
    if (!hasJobActionPermission(actionKey)) {
        throw IllegalAccessException("Permiso $actionKey requerido.")
    }
    val access = getWorkAccess(reservationId).getOrThrow()
    if (!access.canEditConsumables(user.id)) {
        throw IllegalAccessException("Trabajo no asignado al usuario activo.")
    }
    return user
}

internal suspend fun requireOperationalMember(
    getSessionUser: GetSessionUserUseCase,
    hasJobActionPermission: HasJobActionPermissionUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    reservationId: String,
    actionKeys: List<String>
): User {
    val user = requireActiveUser(getSessionUser)
    if (user.role !in setOf(UserRole.ENGINEER, UserRole.OPERATOR)) {
        throw IllegalAccessException("Rol operativo requerido.")
    }
    actionKeys.forEach { key ->
        if (!hasJobActionPermission(key)) {
            throw IllegalAccessException("Permiso $key requerido.")
        }
    }
    val access = getWorkAccess(reservationId).getOrThrow()
    val assigned = when (user.role) {
        UserRole.ENGINEER -> access.canManageLabor(user.id)
        UserRole.OPERATOR -> access.canEditConsumables(user.id)
        else -> false
    }
    if (!assigned) throw IllegalAccessException("Trabajo no asignado al usuario activo.")
    return user
}

internal suspend fun requireWorkReadAccess(
    getSessionUser: GetSessionUserUseCase,
    hasJobActionPermission: HasJobActionPermissionUseCase
): User {
    val user = requireActiveUser(getSessionUser)
    if (!hasJobActionPermission("jobs.read_team")) {
        throw IllegalAccessException("Permiso jobs.read_team requerido.")
    }
    return user
}
