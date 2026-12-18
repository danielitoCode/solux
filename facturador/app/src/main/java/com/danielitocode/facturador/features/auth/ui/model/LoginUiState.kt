package com.danielitocode.facturador.features.auth.ui.model

import com.danielitocode.facturador.features.auth.domain.entities.User

/**
 * Estado de la pantalla operativa de acceso (sin registro).
 */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val isCheckingSession: Boolean = true,
    val errorMessage: String? = null,
    val user: User? = null
) {
    val isAuthenticated: Boolean get() = user != null
    val canSubmit: Boolean
        get() = email.isNotBlank() && password.isNotBlank() && !isLoading
}
