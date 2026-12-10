package com.danielitocode.facturador

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.danielitocode.facturador.features.auth.ui.screen.LoginRoute
import com.danielitocode.facturador.features.auth.ui.viewmodel.AuthViewModel
import com.danielitocode.facturador.infrastructure.ui.navigation.AppNavShell
import com.danielitocode.facturador.ui.theme.FacturadorTheme
import org.koin.androidx.compose.koinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FacturadorTheme {
                AuthGate()
            }
        }
    }
}

@Composable
private fun AuthGate(
    viewModel: AuthViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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
