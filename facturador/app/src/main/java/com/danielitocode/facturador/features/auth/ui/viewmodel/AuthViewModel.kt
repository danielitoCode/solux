package com.danielitocode.facturador.features.auth.ui.viewmodel

import android.util.Log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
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
    private val refreshSession: RefreshSessionUseCase
) : ViewModel() {

    private val sessionLeaseTag = "SESSION_LEASE"
    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        bootstrapSession()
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
            Log.i(sessionLeaseTag, "submitLogin:start")
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            signIn(current.email, current.password)
                .onSuccess { user ->
                    Log.i(sessionLeaseTag, "submitLogin:success userId=${user.id}")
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
                    Log.e(sessionLeaseTag, "submitLogin:failed type=${error.javaClass.simpleName} message=${error.message}", error)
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
     * Revalida sesión (arranque en frío ya cubierto por [bootstrapSession]).
     * Usar al volver de segundo plano: pone [isCheckingSession]=true → UI muestra Splash
     * hasta resolver; Login solo si no hay sesión válida.
     */
    fun revalidateSession() {
        val current = _uiState.value
        // Login no restaura ni renueva sesiones: esa responsabilidad pertenece al Splash inicial.
        if (current.user == null || !current.isAuthenticated) {
            Log.d(sessionLeaseTag, "revalidateSession:skipped unauthenticated")
            return
        }
        if (current.isLoading || current.isCheckingSession) {
            Log.d(sessionLeaseTag, "revalidateSession:skipped busy loading=${current.isLoading} checking=${current.isCheckingSession}")
            return
        }
        Log.i(sessionLeaseTag, "revalidateSession:start userId=${current.user.id}")

        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingSession = true, errorMessage = null) }

            // Refresh valida/renueva token y vuelve a cargar perfil y permisos.
            // Si falla por red, getSessionUser permite restaurar un lease offline válido.
            val refreshed = refreshSession(force = true)
            Log.d(sessionLeaseTag, "revalidateSession:refresh success=${refreshed.isSuccess} error=${refreshed.exceptionOrNull()?.message ?: "none"} userId=${refreshed.getOrNull()?.id ?: "none"}")
            if (refreshed.isSuccess) {
                _uiState.update {
                    it.copy(
                        isCheckingSession = false,
                        user = refreshed.getOrNull()
                    )
                }
                return@launch
            }

            getSessionUser()
                .onSuccess { user ->
                    Log.i(sessionLeaseTag, "revalidateSession:fallback success userId=${user?.id ?: "none"}")
                    _uiState.update {
                        it.copy(isCheckingSession = false, user = user)
                    }
                }
                .onFailure { error ->
                    Log.e(sessionLeaseTag, "revalidateSession:fallback_failed type=${error.javaClass.simpleName} message=${error.message}", error)
                    // Un error transitorio de lectura no equivale a logout.
                    _uiState.update { it.copy(isCheckingSession = false) }
                }
        }
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            Log.i(sessionLeaseTag, "bootstrapSession:start")
            _uiState.update { it.copy(isCheckingSession = true) }
            val result = getSessionUser()
            result
                .onSuccess { user ->
                    Log.i(sessionLeaseTag, "bootstrapSession:success userId=${user?.id ?: "none"}")
                    _uiState.update {
                        it.copy(
                            isCheckingSession = false,
                            user = user
                        )
                    }

                    // La sesión local abre Shell primero; refresh remoto actualiza perfil/grants
                    // sin bloquear arranque ni convertir un fallo de red en logout.
                    if (user != null) {
                        val refreshed = refreshSession(force = true)
                        Log.d(sessionLeaseTag, "bootstrapSession:background_refresh success=${refreshed.isSuccess} error=${refreshed.exceptionOrNull()?.message ?: "none"}")
                        if (refreshed.isSuccess) {
                            _uiState.update { it.copy(user = refreshed.getOrNull()) }
                        }
                    }
                }
                .onFailure { error ->
                    Log.e(sessionLeaseTag, "bootstrapSession:failed type=${error.javaClass.simpleName} message=${error.message}", error)
                    _uiState.update {
                        it.copy(
                            isCheckingSession = false,
                            user = it.user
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
