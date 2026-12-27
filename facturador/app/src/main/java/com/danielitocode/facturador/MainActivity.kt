package com.danielitocode.facturador

import android.util.Log

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.auth.ui.screen.LoginRoute
import com.danielitocode.facturador.features.auth.ui.screen.SplashScreen
import com.danielitocode.facturador.features.auth.ui.viewmodel.AuthViewModel
import com.danielitocode.facturador.infrastructure.ui.navigation.AppNavShell
import com.danielitocode.facturador.ui.foundation.SolarBackdrop
import com.danielitocode.facturador.ui.theme.FacturadorTheme
import org.koin.androidx.compose.koinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FacturadorTheme {
                Box(Modifier.fillMaxSize()) {
                    SolarBackdrop()
                    AuthGate()
                }
            }
        }
    }
}

private enum class AppEntryPhase {
    Splash,
    Login,
    Shell
}

@Composable
private fun AuthGate(
    viewModel: AuthViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // El primer ON_RESUME pertenece al arranque; bootstrapSession() ya valida la sesión.
    // Los siguientes ON_RESUME cubren retorno desde background y desbloqueo.
    var hasPassedFirstResume by remember { mutableStateOf(false) }
    // Primer splash (marca larga); revalidaciones posteriores más cortas.
    var isColdSplash by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                Log.i("SESSION_LEASE", "AuthGate:ON_RESUME first=$hasPassedFirstResume authenticated=${state.isAuthenticated} checking=${state.isCheckingSession}")
                if (!hasPassedFirstResume) {
                    hasPassedFirstResume = true
                    // Cold start: bootstrapSession() ya valida antes de decidir el destino.
                } else {
                    // Solo una sesión activa se revalida; Login nunca inicia comprobaciones.
                    Log.d("SESSION_LEASE", "AuthGate:trigger_revalidation")
                    viewModel.revalidateSession()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    /*
     * Regla única:
     *  - validando sesión → Splash (nunca Login)
     *  - sesión válida → Shell
     *  - sesión inválida → Login
     */
    val phase = when {
        state.isCheckingSession -> AppEntryPhase.Splash
        state.isAuthenticated -> AppEntryPhase.Shell
        else -> AppEntryPhase.Login
    }
    Log.d("SESSION_LEASE", "AuthGate:phase=$phase userId=${state.user?.id ?: "none"} checking=${state.isCheckingSession}")

    AnimatedContent(
        targetState = phase,
        transitionSpec = {
            fadeIn(tween(280)) togetherWith fadeOut(tween(180))
        },
        label = "app-entry",
        modifier = Modifier.fillMaxSize()
    ) { current ->
        when (current) {
            AppEntryPhase.Splash -> {
                SplashScreen(
                    isCheckingSession = state.isCheckingSession,
                    minDisplayMs = if (isColdSplash) 1_400L else 450L,
                    onReady = {
                        // Solo se llama cuando !isCheckingSession (SplashScreen lo garantiza).
                        isColdSplash = false
                    }
                )
            }

            AppEntryPhase.Shell -> {
                AppNavShell(
                    userDisplayName = state.user?.fullName.orEmpty().ifBlank {
                        state.user?.email.orEmpty()
                    },
                    currentUserId = state.user?.id.orEmpty(),
                    onLogout = viewModel::logout
                )
            }

            AppEntryPhase.Login -> {
                LoginRoute(viewModel = viewModel)
            }
        }
    }
}
