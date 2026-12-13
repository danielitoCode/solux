package com.danielitocode.facturador

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.auth.ui.screen.LoginRoute
import com.danielitocode.facturador.features.auth.ui.viewmodel.AuthViewModel
import com.danielitocode.facturador.infrastructure.ui.navigation.AppNavShell
import com.danielitocode.facturador.ui.foundation.SolarBackdrop
import com.danielitocode.facturador.ui.theme.FacturadorTheme
import org.koin.androidx.compose.koinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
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

@Composable
private fun AuthGate(
    viewModel: AuthViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, state.isAuthenticated) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START && state.isAuthenticated) {
                viewModel.onAppForeground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when {
        state.isCheckingSession -> {
            LoginRoute(viewModel = viewModel)
        }

        state.isAuthenticated -> {
            AppNavShell(
                userDisplayName = state.user?.fullName.orEmpty().ifBlank {
                    state.user?.email.orEmpty()
                },
                onLogout = viewModel::logout
            )
        }

        else -> {
            LoginRoute(viewModel = viewModel)
        }
    }
}
