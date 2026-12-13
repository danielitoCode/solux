package com.danielitocode.facturador.features.auth.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.ObserveAuthStateUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.RefreshSessionUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.SignInUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.SignOutUseCase
import com.danielitocode.facturador.features.auth.ui.model.LoginUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuthViewModel(
    private val signIn: SignInUseCase,
    private val signOut: SignOutUseCase,
    private val getSessionUser: GetSessionUserUseCase,
    private val observeAuthState: ObserveAuthStateUseCase,
    private val refreshSession: RefreshSessionUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    /** Hasta que termine bootstrap no dejamos que el flow de auth cierre el gate. */
    @Volatile
    private var sessionBootstrapCompleted: Boolean = false

    init {
        bootstrapSession()
        collectAuthState()
    }

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun onTogglePasswordVisibility() {
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun submitLogin() {
        val current = _uiState.value
        if (!current.canSubmit) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            signIn(current.email, current.password)
                .onSuccess { user ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isCheckingSession = false,
                            user = user,
                            password = "",
                            errorMessage = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = humanizeAuthError(error)
                        )
                    }
                }
        }
    }

    fun logout() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            signOut()
                .onSuccess {
                    _uiState.update {
                        LoginUiState(
                            email = it.email,
                            isCheckingSession = false,
                            isLoading = false,
                            user = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = humanizeAuthError(error)
                        )
                    }
                }
        }
    }

    /**
     * Llamar al volver a foreground (Lifecycle STARTED).
     * Refresca perfil + user_permissions sin bloquear la UI con spinner de login.
     */
    fun onAppForeground() {
        if (!_uiState.value.isAuthenticated) return
        viewModelScope.launch {
            refreshSession(force = true)
                .onSuccess { user ->
                    _uiState.update { it.copy(user = user) }
                }
                .onFailure { /* keep cache */ }
        }
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingSession = true) }
            val result = getSessionUser()
            sessionBootstrapCompleted = true
            result
                .onSuccess { user ->
                    _uiState.update {
                        it.copy(
                            isCheckingSession = false,
                            user = user
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isCheckingSession = false,
                            user = null
                        )
                    }
                }
        }
    }

    private fun collectAuthState() {
        viewModelScope.launch {
            observeAuthState().collect { user ->
                // No cerrar el gate de splash: solo el bootstrap decide isCheckingSession.
                if (!sessionBootstrapCompleted) {
                    if (user != null) {
                        _uiState.update { it.copy(user = user) }
                    }
                    return@collect
                }
                _uiState.update {
                    it.copy(
                        user = user,
                        isCheckingSession = false,
                        isLoading = false
                    )
                }
            }
        }
    }

    private fun humanizeAuthError(error: Throwable): String {
        val raw = error.message.orEmpty()
        return when {
            raw.contains("Invalid login credentials", ignoreCase = true) ->
                "Credenciales incorrectas"
            raw.contains("Email not confirmed", ignoreCase = true) ->
                "Cuenta no confirmada"
            raw.contains("network", ignoreCase = true) ||
                raw.contains("Unable to resolve host", ignoreCase = true) ->
                "Sin conexión. Revisa la red."
            raw.contains("Supabase no configurado", ignoreCase = true) ->
                "Supabase no configurado (local.properties)"
            raw.contains("Perfil staff", ignoreCase = true) ->
                "No hay perfil operativo activo para este usuario"
            raw.contains("obligatorios", ignoreCase = true) ->
                raw
            else -> raw.ifBlank { "No se pudo iniciar sesión" }
        }
    }
}
